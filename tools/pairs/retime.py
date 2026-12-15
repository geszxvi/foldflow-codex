"""Preserve original rendered poses and remove the two Fold ramps in the portrait cuts."""
from motion import *
for name,left,right in [('alloy_3',99,151), ('aurora_3',106,149), ('origami_3',109,170)]:
    path=Path(sys.argv[1])/(name+'_phone.mp4')
    d=changes(read(path))
    # In the join redistribute unique samples by image travel. Keep native
    # timing and full resolution outside it, especially the final release.
    dist=np.r_[0,np.cumsum(d[left:right])]
    n=round(dist[-1]/np.mean([d[left],d[right]]))
    indices=sorted(set(left+int(np.argmin(abs(dist-t))) for t in np.linspace(0,dist[-1],n+1)))
    select=f'lte(n,{left})+gte(n,{right})'+''.join(f'+eq(n,{k})' for k in indices[1:-1])
    out=path.with_name(name+'_continuous.mp4')
    sp.run([ff,'-v','error','-y','-threads','4','-i',path,'-vf',"select='"+select+"',settb=1/60,setpts=N",
        '-an','-c:v','libx264','-preset','fast','-threads','6','-pix_fmt','yuv420p','-crf','15','-maxrate','35M','-bufsize','52M',
        '-colorspace','bt709','-color_trc','bt709','-color_primaries','bt709','-g','120','-r','60','-movflags','+faststart',out],check=True)
    print(out.name,indices,out.stat().st_size,flush=True)