//! z1.c Gaussian coefficients, paired taps and >12px downsample factor.
pub fn kernel(radius:f32)->(f32,Vec<f32>,Vec<f32>) {
    kernel_with_limit(radius,12.0)
}
pub fn kernel_with_limit(radius:f32,limit:f32)->(f32,Vec<f32>,Vec<f32>) {
    if !radius.is_finite()||radius<2.0{return (1.,vec![1.],vec![0.])}
    continuous_kernel(radius,limit)
}
pub(crate) fn continuous_kernel(radius:f32,limit:f32)->(f32,Vec<f32>,Vec<f32>) {
    if !radius.is_finite()||radius<=0.5{return (1.,vec![1.],vec![0.])}
    let limit=if limit.is_finite(){limit.clamp(2.,12.)}else{12.};
    let sigma=radius.min(limit) as f64;
    let mut extent=(-2.0*sigma*sigma*(0.00390625*(sigma*sigma*std::f64::consts::TAU).sqrt()).ln()).sqrt().floor() as usize;
    extent+=extent%2;
    if radius<2. { extent=extent.max(2); }
    let mut weights:Vec<f32>=(0..=extent).map(|i|((-((i*i) as f64)/(2.*sigma*sigma)).exp()/(sigma*sigma*std::f64::consts::TAU).sqrt()) as f32).collect();
    if radius<1. { for weight in weights.iter_mut().skip(1) { *weight *= radius*2.-1.; } }
    let sum=weights[0]+2.*weights.iter().skip(1).sum::<f32>();for w in &mut weights{*w/=sum;}
    let mut paired=vec![weights[0]];let mut offsets=vec![0.];
    for i in (1..extent).step_by(2){let s=weights[i]+weights[i+1];paired.push(s);offsets.push((i as f32*weights[i]+(i+1) as f32*weights[i+1])/s);}
    ((radius/limit).max(1.),paired,offsets)
}

pub(crate) fn sample_axis(size: i32, scale: f32) -> (i32, i32, f32, f32) {
    let length = (size as f32 * scale).round().clamp(1., size as f32) as i32;
    let start = (size - length) / 2;
    let size = size as f32;
    (start, length, (start as f32 + 0.5) / size, ((start + length) as f32 - 0.5) / size)
}

#[cfg(test)]mod tests {
 use super::*;
 #[test]fn normalized(){for r in [0.,1.,2.,9.,12.,16.,22.]{let(s,w,o)=kernel(r);assert!((w[0]+2.*w.iter().skip(1).sum::<f32>()-1.).abs()<0.00001);assert_eq!(w.len(),o.len());assert!(s>=1.);}}
 #[test]
 fn downsample_bounds_are_written_texel_centers() {
     for (size, scale) in [(1, 0.25), (1080, 0.23), (2411, 0.23), (1080, 1.)] {
         let (start, length, min, max) = sample_axis(size, scale);
         for (uv, expected) in [(min, start), (max, start + length - 1)] {
             let texel = uv * size as f32 - 0.5;
             assert!((texel - expected as f32).abs() < 0.0002);
         }
     }
 }
 #[test]
 fn animated_blur_starts_at_identity() {
     let mut previous_center = 1.;
     for radius in [0.49, 0.5, 0.51, 0.75, 1., 1.5, 1.99, 2.] {
         let (_, weights, offsets) = continuous_kernel(radius, 12.);
         assert!(weights[0] <= previous_center);
         assert!(offsets.iter().all(|offset| offset.is_finite()));
         assert!((weights[0] + 2. * weights.iter().skip(1).sum::<f32>() - 1.).abs() < 1e-5);
         previous_center = weights[0];
     }
     assert_eq!(continuous_kernel(2., 12.), kernel(2.));
 }
}
