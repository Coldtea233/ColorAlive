//! Independent GLES frame graph. Resources stay on the EGL thread.
use crate::{blur, gl::*, math, shaders};
use std::ffi::c_void;
mod frame_rear { include!("frame_rear.rs"); }

// SceneMotion owns interpolation and matrices. No second timeline runs on the native side.
const FRAME_FLOATS:usize=60;
const SAIL_CROP:usize=58;
// The steady AOD pose in SceneMotion uses radius .22 and distortion 9.
const SAIL_AOD_RADIUS: f32 = 0.22;
const SAIL_AOD_DISTORTION: f32 = 9.;
struct Frame([f32;FRAME_FLOATS]);
impl Frame {
    fn ratio(&self)->[f32;3]{self.0[0..3].try_into().unwrap()}
    fn lens(&self)->[f32;10]{self.0[3..13].try_into().unwrap()}
    fn matrix(&self,offset:usize)->math::Mat{self.0[offset..offset+16].try_into().unwrap()}
}

const COPY_V: &str = "#version 300 es\nin vec3 a_position;in vec2 a_texCoord0;out vec2 uv;uniform vec2 crop;uniform vec2 center;uniform float flip;void main(){gl_Position=vec4(a_position,1.);vec2 p=a_texCoord0-.5;p.y=mix(p.y,-p.y,flip);uv=p*crop+center;}";
const COPY_F: &str = "#version 300 es\nprecision highp float;in vec2 uv;uniform sampler2D photo;out vec4 color;void main(){color=texture(photo,uv);}";
const LENS_SOURCE_F: &str = "#version 300 es
precision highp float;
in vec2 uv;
uniform sampler2D aodSource;
uniform sampler2D homeSource;
uniform float homeProgress;
out vec4 color;
void main() {
    color = mix(texture(aodSource, uv), texture(homeSource, uv), homeProgress);
}";

unsafe fn program(base: &str) -> Result<Program, String> {
    let v = format!("shader/{base}_vertex.glsl");
    let alternate = format!("shader/{base}_vert.glsl");
    let f = format!("shader/{base}_frag.glsl");
    Program::new(shaders::source(&v).or_else(|| shaders::source(&alternate)).ok_or(&*v)?,
        shaders::source(&f).ok_or(&*f)?).map_err(|e| format!("{base}: {e}"))
}

#[derive(Clone,Copy,Default)]
struct Image { id:u32, width:i32, height:i32 }

#[derive(Default)]
struct SailCache {
    photo: Option<(u32, f32)>,
    raw_ready: bool,
    lock_effect: Option<[f32; 10]>,
    home_effect: Option<[f32; 10]>,
    blur: Option<(usize, f32)>,
}

struct Scene {
    quad:Quad, copy:Program, lens_source:Option<Program>, lock_program:Program, aod_program:Program,
    home_program:Program, home_effect_program:Program, blend:Program, down:Program, gaussian:Program, up:Program,
    targets:Vec<Target>, images:[Image;7], color:[f32;3], frame:Option<[f32;36]>, effects:Option<[f32;20]>, frame_crop:[f32;4],
    w:i32, h:i32, aod:i32, lock:i32, home:i32,
    home_blur_scale: f32,
    sail_crop:Option<[f32;6]>,
    sail_square: bool,
    paired_frame: bool,
    sail_cache: SailCache,
    mode:i32,
}

impl Scene {
    unsafe fn new(w:i32,h:i32,aod:i32,lock:i32,home:i32)->Result<Self,String> {
        let mut targets=Vec::new();
        for _ in 0..6 { targets.push(Target::new(w,h)?); }
        let lock_path=match lock {
            1=>"photo/lock/straightGlass/straight_glass",2=>"photo/lock/curveGlass/curve_glass",
            3=>"photo/lock/groundGlass/ground_glass",5=>"photo/lock/fillMask/fill_mask",
            _=>"photo/lock/original/original",
        };
        let aod_path=if aod==101 {"photo/aod/fullAod/full_aod"}else{"photo/aod/lensPhoto/lens_photo"};
        let blend_path=match aod {0=>"photo/blend/lens/lens_blend",1..=5=>"photo/blend/chromakey/chromakey_blend",101=>"photo/blend/fullCommon/full_common_blend",_=>"photo/blend/common/common_blend"};
        let aod_program=if (1..=5).contains(&aod) {
            // The shared quad uses bottom-up UVs; source masks use top-down RGB
            // and the existing photo targets are bottom-origin FBOs.
            let vertex="#version 300 es\nin vec3 a_position;in vec2 a_texCoord0;uniform mat4 u_modelMatrix;uniform mat4 u_contentMatrix;out vec2 v_snapshot_texCoord;out vec2 v_content_texCoord;out vec2 v_video_texCoord;void main(){gl_Position=u_modelMatrix*vec4(a_position,1.);v_snapshot_texCoord=a_texCoord0;v_video_texCoord=a_texCoord0;v_content_texCoord=(u_contentMatrix*vec4(a_texCoord0,0.,1.)).xy;v_content_texCoord.y=1.-v_content_texCoord.y;}";
            let fragment=shaders::source("shader/photo/aod/chromakey/chromakey_photo_frag.glsl").unwrap()
                .replace("#extension GL_OES_EGL_image_external_essl3 : require", "")
                .replace("samplerExternalOES", "sampler2D")
                .replace("uniform sampler2D u_photo;", "uniform sampler2D u_photo;uniform sampler2D u_frame_photo;uniform bool u_pair;uniform mat3 u_frame_crop;uniform mat3 u_rear_transform;")
                .replace("vec3 finalColor = vec3(0.0);",
                    "vec2 frameUv=(u_frame_crop*vec3(v_snapshot_texCoord-vec2(0.5,348.5/720.0),1.0)).xy;vec3 frameColor=u_pair?texture(u_frame_photo,frameUv).rgb:vec3(0.0);vec3 finalColor=vec3(0.0);")
                // The rear paper rotates and translates independently inside the
                // mask. Unproject its own aperture before applying the user's crop.
                .replace("finalColor = blendNormal(finalColor, u_first_color, videoColor.r);",
                    "vec3 rearColor=u_first_color;if(u_pair&&videoColor.r>0.0){vec2 rearUv=(u_frame_crop*u_rear_transform*vec3(v_snapshot_texCoord,1.0)).xy;rearColor=texture(u_frame_photo,rearUv).rgb;}finalColor=blendNormal(finalColor,rearColor,videoColor.r);")
                .replace("vec3 contentColor = texture(u_photo, v_content_texCoord).rgb;",
                    "vec3 contentColor=u_pair?frameColor:texture(u_photo,v_content_texCoord).rgb;")
                ;
            Program::new(vertex,&fragment)?
        }else{program(aod_path)?};
        let home_path="photo/launcher/original/original";
        let home_effect_path=match home {
            7=>"photo/lock/straightGlass/straight_glass",
            8=>"photo/lock/curveGlass/curve_glass",
            9=>"photo/lock/groundGlass/ground_glass",
            _=>"photo/launcher/original/original",
        };
        Ok(Self {
            quad:Quad::new(),copy:Program::new(COPY_V,COPY_F)?,lock_program:program(lock_path)?,
            lens_source:if aod==0{Some(Program::new(COPY_V,LENS_SOURCE_F)?)}else{None},
            aod_program,home_program:program(home_path)?,home_effect_program:program(home_effect_path)?,blend:program(blend_path)?,
            down:program("blur/down_sample")?,gaussian:program("blur/gaussian")?,up:program("blur/up_sample")?,
            targets,images:[Image::default();7],color:[0.15,0.27,0.32],frame:None,effects:None,frame_crop:[0.5,0.5,1.,0.],w,h,aod,lock,home,home_blur_scale:1.,sail_crop:None,sail_square:false,paired_frame:false,sail_cache:SailCache::default(),mode:0,
        })
    }
    fn copy(&mut self,input:u32,target:usize,aspect:f32,flip:bool) {
        self.copy_crop(input,target,aspect,flip,[0.5,0.5,1.]);
    }
    fn copy_crop(&mut self,input:u32,target:usize,aspect:f32,flip:bool,[x,y,scale]:[f32;3]) {
        let crop = cover_crop(aspect, self.w as f32 / self.h as f32);
        self.copy_region(input, target, flip, [x, y], [crop[0] * scale, crop[1] * scale]);
    }
    fn copy_region(&mut self,input:u32,target:usize,flip:bool,center:[f32;2],crop:[f32;2]) {
        if target == 0 { self.sail_cache.raw_ready = false; }
        self.targets[target].bind();self.copy.bind();self.copy.texture("photo",0,input);
        self.copy.v2("center",center[0],center[1]);self.copy.v2("crop",crop[0],crop[1]);
        self.copy.f("flip",if flip{1.}else{0.});self.quad.draw();
    }
    fn blurred(&mut self,input:u32,radius:f32,limit:f32)->u32 {
        self.blur_texture(input, radius, limit, false)
    }
    fn blur_texture(&mut self,input:u32,radius:f32,limit:f32,continuous:bool)->u32 {
        let minimum = if continuous { 0.5 } else { 2. };
        if radius < minimum { return input; }
        self.sail_cache.blur = None;
        let(factor,weights,offsets)=if continuous { blur::continuous_kernel(radius,limit) }
            else { blur::kernel_with_limit(radius,limit) };
        let s=1./factor;
        let mut matrix=[s,0.,0.,0.,s,0.,(1.-s)/2.,(1.-s)/2.,1.];
        let mut min = [(1.-s)/2.; 2];
        let mut max = [(1.+s)/2.; 2];
        let viewport = if continuous {
            // The blur targets are full-sized. Linear filtering must stay inside
            // the texel-aligned image drawn into their otherwise cleared area.
            let (x, width, left, right) = blur::sample_axis(self.w, s);
            let (y, height, bottom, top) = blur::sample_axis(self.h, s);
            let (w, h) = (self.w as f32, self.h as f32);
            matrix = [width as f32/w,0.,0.,0.,height as f32/h,0.,x as f32/w,y as f32/h,1.];
            min = [left, bottom];
            max = [right, top];
            Some((x, y, width, height))
        } else {
            None
        };
        let bind_downsample = |target: &Target| {
            target.bind();
            if let Some((x, y, width, height)) = viewport {
                unsafe { glViewport(x, y, width, height) };
            }
        };
        let draw_scale = if continuous { 1. } else { s };
        bind_downsample(&self.targets[4]);
        self.down.bind();self.down.f("u_scale",draw_scale);self.down.texture("u_photo",0,input);self.quad.draw();
        for (src,dst,horizontal) in [(4,5,1),(5,4,0)] {
            bind_downsample(&self.targets[dst]);
            self.gaussian.bind();self.gaussian.texture("u_blur_texture",0,self.targets[src].texture);
            self.gaussian.f("u_scale",draw_scale);self.gaussian.m3("u_texture_matrix",&matrix);
            self.gaussian.array("u_weights",&weights);self.gaussian.array("u_offsets",&offsets);self.gaussian.i("u_radius",weights.len() as i32);
            self.gaussian.i("u_horizontal",horizontal);self.gaussian.v2("u_step",1./self.w as f32,1./self.h as f32);
            self.gaussian.v2("u_texture_min",min[0],min[1]);self.gaussian.v2("u_texture_max",max[0],max[1]);
            self.quad.draw();
        }
        self.targets[5].bind();self.up.bind();self.up.texture("u_photo",0,self.targets[4].texture);self.up.m3("u_texture_matrix",&matrix);
        let (min, max) = if continuous { (min, max) } else { ([0.; 2], [1.; 2]) };
        self.up.v2("u_texture_min",min[0],min[1]);self.up.v2("u_texture_max",max[0],max[1]);self.quad.draw();
        self.targets[5].texture
    }
    unsafe fn lock_pass(&mut self,frame:&Frame,strength:f32) {
        self.lock_pass_from(frame, strength, self.targets[0].texture);
    }
    unsafe fn lock_pass_from(&mut self,frame:&Frame,strength:f32,input:u32) {
        if self.lock==6 {
            self.gaussian_photo_pass(input,1,strength);
            return;
        }
        let effect=self.effect_values(frame,0);
        self.targets[1].bind();
        if self.lock==4 {glClearColor(self.color[0],self.color[1],self.color[2],1.);glClear(0x4000);return;}
        let p=&mut self.lock_program;p.bind();p.texture("u_lockTex",0,input);p.texture("u_texture",0,input);
        p.v4("u_display_uv_rect",[0.,0.,1.,1.]);p.v3("u_color",self.color);
        if self.lock==1||self.lock==2 {
            let g=&effect;
            p.f("u_tiling", 1. + (g[0] - 1.) * strength);
            p.f("u_lineWidth",g[1]);p.f("u_lineOffset",g[2]);p.f("u_maskThreshold",g[3]);
            p.v2("u_offsetStrength", g[4] * strength, g[5] * strength);
            p.f("u_lineFrequency",40.);p.f("u_lineAmplitude",0.045);
        } else if self.lock==3 {
            ground_uniforms(p, self.images[1], self.images[2], &effect, strength);
        }
        self.quad.draw();
    }
    unsafe fn aod_pass(&mut self,frame:&Frame,decor:u32,direct:bool,lens_target:usize) {
        if self.aod<0 {self.targets[2].bind();return;}
        if (1..=5).contains(&self.aod) {
            let Some(f)=self.frame else{self.targets[2].bind();return;};
            let image=self.images[5];
            let source=if image.id==0 {self.blurred(self.targets[1].texture,f[33],12.)}else{self.targets[1].texture};
            let frame_texture=if self.aod==1&&image.id!=0 {self.blurred(image.id,f[33],12.)}else{image.id};
            self.targets[2].bind();let p=&mut self.aod_program;p.bind();
            p.texture("u_photo",0,source);
            // Custom frames expand into the current screen's texture selection.
            let endpoint=if self.aod==1&&self.images[5].id!=0&&frame.ratio()[1]>0.{1}else{3};
            p.texture("u_launcher_effect",1,self.targets[endpoint].texture);
            p.i("u_pair",if self.aod==1&&image.id!=0{1}else{0});
            if image.id!=0{
                p.texture("u_frame_photo",3,frame_texture);
                // Square selection in original image coordinates. The front
                // mask's photo width is 320/720 of the square mesh. Keep image
                // aspect while its lower edge is covered by the paper border.
                let [cx,cy,size,angle]=self.frame_crop;
                let pixels=image.width.min(image.height) as f32*size*720./320.;
                let (s,c)=angle.to_radians().sin_cos();
                let x=pixels/image.width as f32;let y=pixels/image.height as f32;
                p.m3("u_frame_crop",&[c*x,-s*y,0.,s*x,c*y,0.,cx,cy,1.]);
                p.m3("u_rear_transform",&frame_rear::matrix(f[34]));
            }
            p.texture("u_snapshot",2,self.images[0].id);p.texture("u_green_screen",2,self.images[0].id);
            let alpha=if self.aod==1&&image.id!=0 {f[32].min(sample_weight(frame))}else{f[32]};
            p.i("u_use_snapshot",1);p.f("u_photo_alpha",alpha);p.v3("u_first_color",self.color);
            p.m4("u_modelMatrix",f[0..16].try_into().unwrap());
            p.m4("u_contentMatrix",f[16..32].try_into().unwrap());
            p.m4("u_video_transform",&math::ID);self.quad.draw();return;
        }
        if self.aod==101 {
            self.targets[2].bind();let p=&mut self.aod_program;p.bind();p.texture("u_lockTex",0,self.targets[1].texture);
            p.texture("u_grayTex1",1,self.images[3].id);p.f("u_alpha1",frame.0[21]);self.quad.draw();return;
        }
        let l=frame.lens();
        let source=self.lens_blur(lens_target,l[0]);
        if direct {
            glBindFramebuffer(0x8D40,0);
            glViewport(0,0,self.w,self.h);
        } else {
            self.targets[2].bind();
        }
        let p=&mut self.aod_program;p.bind();p.texture("u_photo",0,source);p.texture("u_lens_decorator",1,decor);
        p.f("u_lens_scale",l[1]);p.f("u_zoom",1./(l[1].min(0.5)*4.));p.f("u_aspect_ratio",self.h as f32/self.w as f32);p.f("u_aspect_ratio_reciprocal",self.w as f32/self.h as f32);
        p.f("u_distortion",l[2]/l[1]);p.f("u_decorator_alpha",l[3]);p.v3("u_translation",[l[5],l[6],0.]);p.f("u_dark_strength",0.);
        p.f("u_ripple_radius",l[8]);p.f("u_ripple_boundary",0.12);
        // Adapt official top-origin sampling to the graph's bottom-origin FBO.
        let matrix=frame.matrix(25);
        let matrix=math::mul(math::translate(0.,1.),math::mul(math::scale(1.,-1.),matrix));
        p.m4("u_texture_matrix",&matrix);p.m4("u_decorator_matrix",&frame.matrix(41));self.quad.draw();
    }
    fn lens_blur(&mut self, target: usize, radius: f32) -> u32 {
        if self.sail_cache.blur == Some((target, radius)) {
            return self.targets[5].texture;
        }
        let input = self.targets[target].texture;
        let source = self.blurred(input, radius, 12.);
        if source != input && (target == 1 || target == 3) {
            self.sail_cache.blur = Some((target, radius));
        }
        source
    }
    fn same_screen_source(&self) -> bool {
        self.images[4].id == 0 && match self.home {
            10 => self.lock == 6 && self.home_blur_scale == 1.,
            _ => self.lock == self.home - 6,
        }
    }
    fn shared_gaussian_handoff(&self) -> bool {
        self.images[4].id == 0 && self.lock == 6 && self.home == 10 && self.home_blur_scale != 1.
    }
    fn crop_weight(&self, frame: &Frame) -> f32 {
        if self.images[6].id == 0 { 0. } else { frame.0[SAIL_CROP].clamp(0.,1.) }
    }
    fn crop_sail_source(&mut self, target: usize, weight: f32, frame: &Frame) {
        let sample=self.images[6];
        let aspect = sample.width as f32 / sample.height as f32;
        if self.sail_square {
            if let Some(selection) = self.sail_crop {
                let lens = frame.lens();
                let matrix = frame.matrix(25);
                // The inverse photo transform includes the rotation pivot; map
                // the chosen center to the center actually seen by the lens.
                let center = [
                    matrix[0] * (2. * lens[5]) + matrix[4] * (2. * lens[6]) + matrix[12],
                    matrix[1] * (2. * lens[5]) + matrix[5] * (2. * lens[6]) + matrix[13],
                ];
                let (center, span) = square_sail_region(
                    aspect, self.w as f32 / self.h as f32, center, selection, weight,
                );
                self.copy_region(sample.id, target, true, center, span);
                return;
            }
        }
        let crop=self.sail_crop.map_or([0.5,0.5,1.],|[x,y,zoom,lx,ly,lzoom]|{
            [lx+(x-lx)*weight,ly+(y-ly)*weight,1./lzoom+(1./zoom-1./lzoom)*weight]
        });
        self.copy_crop(sample.id,target,aspect,true,crop);
    }
    unsafe fn lens_input(&mut self, photo: u32, aspect: f32, frame: &Frame) -> usize {
        let [_, _, home_weight] = frame.ratio();
        let weight = self.crop_weight(frame);
        let same_source = self.same_screen_source();
        if weight >= 1. && home_weight <= 0. {
            self.crop_sail_source(0, weight, frame);
            return 0;
        }
        let filter = if weight > 0. && same_source && matches!(self.lock, 1..=3 | 6) {
            Some((false, 1.))
        } else if weight > 0. || (home_weight > 0. && home_weight < 1.) {
            self.filter_handoff(home_weight, true)
        } else {
            None
        };
        if let Some((use_home, strength)) = filter {
            let input = if weight > 0. {
                self.crop_sail_source(0, weight, frame);
                self.targets[0].texture
            } else {
                self.sail_photo(photo, aspect)
            };
            let strength = strength * (1. - weight);
            if strength == 0. || (use_home && self.home == 6) || (!use_home && self.lock == 0) {
                return 0;
            }
            return self.transition_effect(frame, input, use_home, strength, home_weight);
        }

        self.prepare_sail_sources(photo, aspect, frame, home_weight < 1. || same_source,
            home_weight > 0. && !same_source);
        let reveal_home = !same_source && home_weight > 0.;
        if reveal_home && home_weight >= 1. {
            return 3;
        }
        let target=if weight>0. {
            let crop_target = if reveal_home { 2 } else { 0 };
            self.crop_sail_source(crop_target, weight, frame);
            crop_target
        }else{1};
        if !reveal_home {
            return target;
        }

        // Distinct photos share the same geometric transform and hand off uniformly.
        let Some(program) = &mut self.lens_source else { return target; };
        self.sail_cache.raw_ready = false;
        self.targets[0].bind();
        program.bind();
        program.texture("aodSource",0,self.targets[target].texture);
        program.texture("homeSource",1,self.targets[3].texture);
        program.v2("crop",1.,1.);
        program.v2("center",0.5,0.5);
        program.f("flip",0.);
        program.f("homeProgress",home_weight);
        self.quad.draw();
        0
    }
    unsafe fn home_pass(&mut self,frame:&Frame,strength:f32) {
        self.home_pass_from(frame, strength, self.targets[0].texture);
    }
    unsafe fn home_pass_from(&mut self,frame:&Frame,strength:f32,input:u32) {
        if self.home==10 {
            self.gaussian_photo_pass(input,3,strength * self.home_blur_scale);
            return;
        }
        let effect=self.effect_values(frame,10);
        self.targets[3].bind();
        let style=self.home.saturating_sub(6);
        if style==0 {
            let p=&mut self.home_program;p.bind();p.texture("u_texture",0,input);p.v3("u_color",self.color);p.v4("u_display_uv_rect",[0.,0.,1.,1.]);self.quad.draw();return;
        }
        let p=&mut self.home_effect_program;p.bind();p.texture("u_lockTex",0,input);p.texture("u_texture",0,input);
        p.v4("u_display_uv_rect",[0.,0.,1.,1.]);p.v3("u_color",self.color);
        if style==1||style==2 {
            p.f("u_tiling", 1. + (effect[0] - 1.) * strength);
            p.f("u_lineWidth",effect[1]);p.f("u_lineOffset",effect[2]);p.f("u_maskThreshold",effect[3]);
            p.v2("u_offsetStrength", effect[4] * strength, effect[5] * strength);
            p.f("u_lineFrequency",40.);p.f("u_lineAmplitude",0.045);
        } else {
            ground_uniforms(p, self.images[1], self.images[2], &effect, strength);
        }
        self.quad.draw();
    }
    fn effect_values(&self,frame:&Frame,offset:usize)->[f32;10] {
        if let Some(values)=self.effects {return values[offset..offset+10].try_into().unwrap();}
        let mut values=[0.;10];values[..8].copy_from_slice(&frame.0[13..21]);values[8..].copy_from_slice(&frame.0[23..25]);values
    }
    fn gaussian_photo_pass(&mut self,input:u32,target:usize,strength:f32) {
        let radius=(self.w.min(self.h) as f32*0.048).max(2.)*strength;
        let texture=self.blur_texture(input,radius,12.,true);
        self.copy(texture,target,self.w as f32/self.h as f32,false);
    }
    fn select_sail_photo(&mut self, photo: u32, aspect: f32) {
        if self.sail_cache.photo != Some((photo, aspect)) {
            self.sail_cache = SailCache { photo: Some((photo, aspect)), ..SailCache::default() };
        }
    }
    fn sail_photo(&mut self, photo: u32, aspect: f32) -> u32 {
        self.select_sail_photo(photo, aspect);
        if !self.sail_cache.raw_ready {
            self.copy(photo, 0, aspect, true);
            self.sail_cache.raw_ready = true;
        }
        self.targets[0].texture
    }
    unsafe fn prepare_sail_sources(&mut self, photo: u32, aspect: f32, frame: &Frame, lock: bool, home: bool) {
        self.select_sail_photo(photo, aspect);
        let lock_effect = if (1..=3).contains(&self.lock) { self.effect_values(frame, 0) } else { [0.; 10] };
        let home_effect = if (7..=9).contains(&self.home) { self.effect_values(frame, 10) } else { [0.; 10] };
        let draw_lock = lock && self.sail_cache.lock_effect != Some(lock_effect);
        let draw_home = home && self.sail_cache.home_effect != Some(home_effect);
        if draw_lock || draw_home {
            self.sail_cache.blur = None;
        }
        let home_photo = self.images[4];
        if draw_lock || (draw_home && home_photo.id == 0) {
            self.sail_photo(photo, aspect);
        }
        if draw_lock {
            self.lock_pass(frame,1.);
            self.sail_cache.lock_effect = Some(lock_effect);
        }
        if draw_home {
            if home_photo.id != 0 {
                self.copy(home_photo.id, 0, home_photo.width as f32 / home_photo.height as f32, true);
            }
            self.home_pass(frame,1.);
            self.sail_cache.home_effect = Some(home_effect);
        }
    }
    fn filter_handoff(&self, progress: f32, sail: bool) -> Option<(bool, f32)> {
        if self.images[4].id != 0 || self.same_screen_source() {
            return None;
        }
        if self.shared_gaussian_handoff() {
            return Some((true, 1.));
        }
        filter_strength(self.lock, self.home, progress, sail)
    }
    unsafe fn transition_effect(&mut self, frame: &Frame, input: u32, use_home: bool, strength: f32, home_progress: f32) -> usize {
        if use_home {
            self.sail_cache.home_effect = None;
            if matches!(self.sail_cache.blur, Some((3, _))) { self.sail_cache.blur = None; }
            if self.shared_gaussian_handoff() {
                // One pass interpolates the radius when both effects use the same photo.
                let scale = 1. + (self.home_blur_scale - 1.) * home_progress;
                self.gaussian_photo_pass(input, 3, strength * scale);
            } else {
                self.home_pass_from(frame, strength, input);
            }
            3
        } else {
            self.sail_cache.lock_effect = None;
            if matches!(self.sail_cache.blur, Some((1, _))) { self.sail_cache.blur = None; }
            self.lock_pass_from(frame, strength, input);
            1
        }
    }
    unsafe fn draw(&mut self,photo:u32,decor:u32,aspect:f32,frame:&Frame) {
        let mut ratio=frame.ratio();
        let lens_visible=self.aod==0&&(ratio[0]>0.||self.mode==0);
        let aod_visible=ratio[0]>0.||lens_visible;
        let lock_visible=ratio[1]>0.||(aod_visible&&self.aod>=0);
        let home_visible=ratio[2]>0.;
        let awake_filter = if self.mode != 0 && ratio[0] == 0. && lock_visible && home_visible {
            self.filter_handoff(ratio[2] / (ratio[1] + ratio[2]), self.aod == 0)
        } else {
            None
        };
        let mut lens_target = 0;
        if lens_visible {
            lens_target = self.lens_input(photo, aspect, frame);
        } else if let Some((use_home, strength)) = awake_filter {
            let input = if self.aod == 0 {
                self.sail_photo(photo, aspect)
            } else {
                self.copy(photo, 0, aspect, true);
                self.targets[0].texture
            };
            self.transition_effect(frame, input, use_home, strength, ratio[2] / (ratio[1] + ratio[2]));
            ratio = if use_home { [0.,0.,1.] } else { [0.,1.,0.] };
        } else if self.aod == 0 {
            self.prepare_sail_sources(photo, aspect, frame, lock_visible, home_visible);
        } else {
            if lock_visible||home_visible {self.copy(photo,0,aspect,true);}
            if lock_visible{self.lock_pass(frame,1.);}
            if home_visible||(1..=5).contains(&self.aod)&&aod_visible{
                let home=if self.paired_frame{Image::default()}else{self.images[4]};
                if home.id!=0{self.copy(home.id,0,home.width as f32/home.height as f32,true);}
                self.home_pass(frame,1.);
            }
        }
        // The lens is already the final opaque frame unless a tint must still be applied.
        let direct = lens_visible && frame.0[57] <= 0.01;
        if aod_visible{self.aod_pass(frame,decor,direct,lens_target);}
        if direct{return;}
        glBindFramebuffer(0x8D40,0);glViewport(0,0,self.w,self.h);self.blend.bind();
        self.blend.texture("u_aod_effect",0,self.targets[2].texture);self.blend.texture("u_lock_effect",1,self.targets[1].texture);self.blend.texture("u_launcher_effect",2,self.targets[3].texture);
        self.blend.v3("u_ratio",ratio);self.blend.f("u_dark_strength",frame.0[57]);self.blend.i("u_support_lock_launcher_blend",frame.0[58] as i32);
        self.blend.i("u_use_lens",if lens_visible{1}else{0});
        self.quad.draw();
    }
}

fn ground_uniforms(program: &mut Program, gray: Image, mask: Image, effect: &[f32; 10], strength: f32) {
    program.texture("u_grayTex", 1, gray.id);
    program.texture("u_maskTex", 2, mask.id);
    program.v2("u_maskOffset", effect[8], effect[9]);
    program.f("u_minGray", ground_level(effect[6], strength));
    program.f("u_maskThreshold", ground_level(effect[7], strength));
    program.v2("u_dudv", 1. / gray.width.max(1) as f32, 1. / gray.height.max(1) as f32);
}

fn ground_level(level: f32, strength: f32) -> f32 {
    // Sweep the original grain mask while restoring its refraction from zero.
    level * strength + (1. - strength)
}

fn filter_strength(lock: i32, home: i32, progress: f32, sail: bool) -> Option<(bool, f32)> {
    if !matches!(lock, 0..=3 | 6) || !(matches!(home, 7..=10) || sail && home == 6) {
        return None;
    }
    if lock == 0 { return Some((true, progress)); }
    if home == 6 { return Some((false, 1. - progress)); }
    // Between different filters, pass through the original image so the
    // transition never overlays two displaced copies of the same photo.
    let strength = (2. * progress - 1.).abs();
    Some((progress >= 0.5, strength * strength * (3. - 2. * strength)))
}

#[cfg(test)]
mod tests {
    use super::{filter_strength, ground_level, sail_aod_diameter, square_sail_region};

    #[test]
    fn square_sail_uses_full_crop_and_rejoins_lock_viewport() {
        let (image, screen) = (1.6, 0.45);
        let selection = [0.64, 0.38, 2., 0.77, 0.45, 1.5];
        for lens in [[0.5, 0.5], [0.63, 0.42]] {
            let (center, span) = square_sail_region(image, screen, lens, selection, 1.);
            let diameter = sail_aod_diameter();
            let close = |actual: f32, expected: f32| assert!((actual - expected).abs() < 1e-6);
            close(center[0] + (lens[0] - 0.5) * span[0], selection[0]);
            close(center[1] - (lens[1] - 0.5) * span[1], selection[1]);
            close(span[0] * diameter * image, 1. / selection[2]);
            close(span[1] * diameter * screen, 1. / selection[2]);
            let (center, span) = square_sail_region(image, screen, lens, selection, 0.);
            assert_eq!(center, [selection[3], selection[4]]);
            assert_eq!(span, [screen / image / selection[5], 1. / selection[5]]);
        }
    }

    #[test]
    fn original_to_frosted_glass_uses_one_filter_throughout() {
        for sail in [false, true] {
            for (progress, expected) in [(0., 1.), (0.25, 0.75), (0.75, 0.25), (1., 0.)] {
                let (use_home, strength) = filter_strength(0, 9, progress, sail).unwrap();
                assert!(use_home);
                assert_eq!(ground_level(0., strength), expected);
            }
        }
        assert_eq!(ground_level(0.4, 0.), 1.);
        assert_eq!(ground_level(0.4, 1.), 0.4);
    }
}

// Hand the expanding shape back to its normal texture before the screen changes.
fn sample_weight(frame:&Frame)->f32 {
    let t=((frame.ratio()[0]-0.35)/0.60).clamp(0.,1.);
    t*t*(3.-2.*t)
}

fn cover_crop(image: f32, viewport: f32) -> [f32; 2] {
    [f32::min(1., viewport / image), f32::min(1., image / viewport)]
}

fn sail_aod_diameter() -> f32 {
    // The shader's radial mapping is zoom * r * (2 - distortion * r^2).
    let distortion = SAIL_AOD_DISTORTION / SAIL_AOD_RADIUS;
    let peak = (2. / (3. * distortion)).sqrt().min(SAIL_AOD_RADIUS);
    let mapped = |r: f32| (r * (2. - distortion * r * r)).abs();
    let zoom = 1. / (4. * SAIL_AOD_RADIUS);
    2. * zoom * mapped(peak).max(mapped(SAIL_AOD_RADIUS))
}

fn square_sail_region(
    image: f32, screen: f32, lens_center: [f32; 2],
    [x, y, zoom, lock_x, lock_y, lock_zoom]: [f32; 6], weight: f32,
) -> ([f32; 2], [f32; 2]) {
    let [square_w, square_h] = cover_crop(image, 1.);
    let [lock_w, lock_h] = cover_crop(image, screen);
    let diameter = sail_aod_diameter();
    let width = square_w / (zoom * diameter);
    let height = square_h / (zoom * diameter * screen);
    let mix = |awake: f32, aod: f32| awake + (aod - awake) * weight;
    (
        [mix(lock_x, x - (lens_center[0] - 0.5) * width),
         mix(lock_y, y + (lens_center[1] - 0.5) * height)],
        [mix(lock_w / lock_zoom, width), mix(lock_h / lock_zoom, height)],
    )
}

#[no_mangle]
pub unsafe extern "system" fn Java_org_coloralive_NativeScene_sailCrop(_: *mut c_void,_:*mut c_void,handle:i64,x:f32,y:f32,zoom:f32,lx:f32,ly:f32,lzoom:f32,square:u8) {
    if handle!=0 {
        let scene = &mut *(handle as *mut Scene);
        scene.sail_crop=Some([x,y,zoom,lx,ly,lzoom]);
        scene.sail_square=square!=0;
    }
}

#[no_mangle]
pub unsafe extern "system" fn Java_org_coloralive_NativeScene_create(_: *mut c_void,_:*mut c_void,w:i32,h:i32,mode:i32,aod:i32,lock:i32,home:i32)->i64 {
    if w<=0||h<=0||!(0..=2).contains(&mode)||![-1,0,1,2,3,4,5,101].contains(&aod)||!(0..=6).contains(&lock)||!(6..=10).contains(&home) {return 0;}
    match Scene::new(w,h,aod,lock,home){Ok(s)=>Box::into_raw(Box::new(s)) as i64,Err(e)=>{log(&e);0}}
}
#[no_mangle]
pub unsafe extern "system" fn Java_org_coloralive_NativeScene_homeBlurScale(
    _: *mut c_void, _: *mut c_void, handle: i64, scale: f32,
) {
    if handle != 0 && (0. ..=2.).contains(&scale) {
        let scene = &mut *(handle as *mut Scene);
        if scene.home_blur_scale != scale {
            scene.home_blur_scale = scale;
            scene.sail_cache.home_effect = None;
            scene.sail_cache.blur = None;
        }
    }
}
#[no_mangle]
pub unsafe extern "system" fn Java_org_coloralive_NativeScene_texture(_: *mut c_void,_:*mut c_void,handle:i64,slot:i32,id:i32,w:i32,h:i32) {
    if handle!=0 && (0..7).contains(&slot) && id>0 && w>0 && h>0 {
        let scene = &mut *(handle as *mut Scene);
        scene.images[slot as usize]=Image{id:id as u32,width:w,height:h};
        scene.sail_cache = SailCache::default();
    }
}
#[no_mangle]
pub unsafe extern "system" fn Java_org_coloralive_NativeScene_frameCrop(_: *mut c_void,_:*mut c_void,handle:i64,x:f32,y:f32,size:f32,angle:f32,paired:u8) {
    if handle!=0&&[x,y,size,angle].iter().all(|v|v.is_finite())&&
        (0.0..=1.0).contains(&x)&&(0.0..=1.0).contains(&y)&&(0.05..=1.0).contains(&size)&&(-45.0..=45.0).contains(&angle){
        let scene = &mut *(handle as *mut Scene);
        scene.frame_crop=[x,y,size,angle];
        scene.paired_frame=paired!=0;
    }
}
#[no_mangle]
pub unsafe extern "C" fn alive_scene_frame(handle:i64,values:*const f32,count:usize)->u8 {
    if handle==0||values.is_null()||count!=36{return 0;}
    let mut data=[0.;36];std::ptr::copy_nonoverlapping(values,data.as_mut_ptr(),36);
    if data.iter().any(|v|!v.is_finite())||data[35]!=1.||!(0.0..=1.0).contains(&data[32]){return 0;}
    (*(handle as *mut Scene)).frame=Some(data);1
}
#[no_mangle]
pub unsafe extern "C" fn alive_scene_effects(handle:i64,values:*const f32,count:usize)->u8 {
    if handle==0||values.is_null()||count!=20{return 0;}
    let mut data=[0.;20];std::ptr::copy_nonoverlapping(values,data.as_mut_ptr(),20);
    if data.iter().any(|v|!v.is_finite()){return 0;}
    (*(handle as *mut Scene)).effects=Some(data);1
}
#[cfg(target_os="android")]
#[no_mangle]
pub unsafe extern "system" fn Java_org_coloralive_NativeScene_effects(env:*mut jni_sys::JNIEnv,_:jni_sys::jclass,handle:i64,buffer:jni_sys::jobject)->u8 {
    if env.is_null()||buffer.is_null(){return 0;}let jni=&**env;
    if jni.GetDirectBufferCapacity.unwrap()(env,buffer)!=80{return 0;}
    alive_scene_effects(handle,jni.GetDirectBufferAddress.unwrap()(env,buffer).cast(),20)
}
#[cfg(target_os="android")]
#[no_mangle]
pub unsafe extern "system" fn Java_org_coloralive_NativeScene_frame(env:*mut jni_sys::JNIEnv,_:jni_sys::jclass,handle:i64,buffer:jni_sys::jobject)->u8 {
    if env.is_null()||buffer.is_null(){return 0;}let jni=&**env;
    if jni.GetDirectBufferCapacity.unwrap()(env,buffer)!=144{return 0;}
    alive_scene_frame(handle,jni.GetDirectBufferAddress.unwrap()(env,buffer).cast(),36)
}
#[no_mangle]
pub unsafe extern "system" fn Java_org_coloralive_NativeScene_tint(_: *mut c_void,_:*mut c_void,handle:i64,color:i32) {
    if handle!=0 {
        let scene = &mut *(handle as *mut Scene);
        scene.color=[((color>>16)&255) as f32/255.,((color>>8)&255) as f32/255.,(color&255) as f32/255.];
        scene.sail_cache = SailCache::default();
    }
}
#[no_mangle]
pub unsafe extern "C" fn alive_scene_render(handle:i64,photo:i32,decor:i32,aspect:f32,values:*const f32,count:usize)->u8 {
    if handle==0||photo<=0||decor<=0||!aspect.is_finite()||aspect<=0.||values.is_null()||count!=FRAME_FLOATS{return 0;}
    let mut frame=Frame([0.;FRAME_FLOATS]);
    std::ptr::copy_nonoverlapping(values,frame.0.as_mut_ptr(),FRAME_FLOATS);
    if frame.0.iter().any(|v|!v.is_finite())||frame.0[4]<=0.||frame.0[59]!=1.{return 0;}
    (*(handle as *mut Scene)).draw(photo as u32,decor as u32,aspect,&frame);1
}

#[cfg(target_os="android")]
#[no_mangle]
pub unsafe extern "system" fn Java_org_coloralive_NativeScene_render(env:*mut jni_sys::JNIEnv,_:jni_sys::jclass,handle:i64,photo:i32,decor:i32,aspect:f32,buffer:jni_sys::jobject,mode:i32)->u8 {
    if env.is_null()||buffer.is_null()||handle==0||!(0..=2).contains(&mode){return 0;}
    let jni=&**env;
    let capacity=jni.GetDirectBufferCapacity.unwrap()(env,buffer);
    if capacity!=(FRAME_FLOATS*4) as i64{return 0;}
    let address=jni.GetDirectBufferAddress.unwrap()(env,buffer);
    (*(handle as *mut Scene)).mode=mode;
    alive_scene_render(handle,photo,decor,aspect,address.cast(),FRAME_FLOATS)
}
#[no_mangle]
pub unsafe extern "system" fn Java_org_coloralive_NativeScene_destroy(_: *mut c_void,_:*mut c_void,handle:i64) {if handle!=0 {drop(Box::from_raw(handle as *mut Scene));}}
