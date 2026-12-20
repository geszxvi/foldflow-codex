"""GPU scene renderer for continuous phone and independent paired 60 fps cuts."""
from pathlib import Path
import os,sys,subprocess as sp,moderngl as gl,numpy as np
base=Path(__file__).resolve().parent
ff=os.getenv("FFMPEG","ffmpeg")
out=Path(sys.argv[1]);out.mkdir(exist_ok=True,parents=True)
ctx=gl.create_standalone_context(require=430)
vs="""#version 430
void main(){gl_Position=vec4((gl_VertexID==1?3.:-1.),(gl_VertexID==2?3.:-1.),0.,1.);}"""
def source(f):
    return (base/f).read_text(encoding="utf-8")
def travel(t):
    t=min(1.,max(0.,t))
    return t*t*(6.-8.*t+3.*t*t)
def flow(t):
    t=min(1.,max(0.,t))
    return .26*(1.-(1.-t)**4)+.74*travel(t)
materials=('cymatics_v1','velvet_v1','moire_v1')
orbital=('saturn_v2','earth_v1')
comparison=('horizon_v2','hoarfrost_v2')
four=('parade_v1','jupiter_v1','polar_v1','express_v1')
duo=('eclipse_v1','star_v1')
winter=('abyss_v1','alpine_v1','arctic_v1')
solstice=winter+duo+four+orbital+comparison+('noel_v2','horizon_v1','saturn_v1','hoarfrost_v1','noel_v1')
def program(name):
    if name in winter:
        from north.north import scene
        return scene(ctx,name.split('_')[0],lambda f:source(f if f=='stellar.glsl' else 'north/'+f),vs)
    if name in duo:
        from duo.duo import scene
        return scene(ctx,name,lambda f:source(f if f=='stellar.glsl' else 'comparison/film.frag' if f=='film.frag' else 'duo/'+f),vs)
    if name in four:
        from winterspace.four import scene
        return scene(ctx,name,lambda f:source(f if f=='stellar.glsl' else 'comparison/film.frag' if f=='film.frag' else 'winterspace/'+f),vs)
    if name in comparison:
        from comparison.scene import scene
        return scene(ctx,name,lambda f:source(f if f=='stellar.glsl' else 'comparison/'+f),vs)
    if name in orbital:
        from orbit import scene
        return scene(ctx,name,source,vs)
    if name=='noel_v2':
        from noel2.pine import scene
        return scene(ctx,lambda f:source(f if f=="stellar.glsl" else "noel2/"+f),vs)
    if name in solstice:
        from solstice import scene
        return scene(ctx,name,source,vs)
    if name in materials:
        from materials import scene
        return scene(ctx,name,source,vs)
    if name=='resonance_v2':
        # Continue from the parametrized torus, including the formation itself.
        v=source('loop.vert').replace('uniform float unfold;', 'uniform float unfold,grow;')
        v=v.replace('.79+1.31*f','-1.24+2.03*grow+1.31*f').replace('old*=', 'old*=.338+.662*grow; old*=')
        v=v.replace('-.65+.24','-1.10+.45*grow+.24').replace('-1.07+.52','-1.41+.34*grow+.52')
        frag=source('loop.frag').replace('const float grow=1.;','uniform float grow;')
        prog=ctx.program(vertex_shader=v,fragment_shader=frag)
        faces=np.arange(896*193,dtype='i4').reshape(896,193)[:,:192].reshape(-1,1)+np.array([[0,193,194,0,194,1]],'i4')
        vao=ctx.vertex_array(prog,[],ctx.buffer(faces))
        return prog,True,lambda:vao.render()
    if name in ('beyond_v1','leviathan_v1'):
        from worlds import scene
        return scene(ctx,name,source,vs)
    if name in ('cascade_v1','domino_v1'):
        from surfaces import surface
        return surface(ctx,name,source)
    if name in ('kinetic_v1','infinity_v1'):
        from solids import mesh
        return mesh(ctx,name,source)
    file={'resonance_1':'../resonance/resonance.frag','magnetism_v1':'magnetism.frag','morphogenesis_v1':'morphogenesis.frag'}[name]
    frag=source(file)
    if name=='magnetism_v1':
        frag=frag.replace('join=smoothstep(.02,.38,f);','join=smoothstep(0.,.38,f);').replace('field=smoothstep(.08,.98,f);','field=smoothstep(.04,.98,f);').replace('late=smoothstep(.014*i,','late=smoothstep(.006*i,')
    prog=ctx.program(vertex_shader=vs,fragment_shader=frag)
    vao=ctx.vertex_array(prog,[])
    return prog,False,lambda:vao.render(vertices=3)
def pose(name,role,i):
    if name in winter:
        def ease(t):
            t=min(1.,max(0.,t))
            return t*t*(3.-2.*t)
        if role=='cover':return ease(i/111),0.
        if role=='inner':
            t=min(1.,i/198)
            return 1.,.72*ease(t)+.28*t*(2.-t)
        return ease(i/166),ease((i-79)/237)
    if name=='noel_v2':
        if role=='cover':return travel(i/106),0.
        if role=='inner':return 1.,flow(i/194)
        return travel(i/172),travel((i-68)/246)
    if name=='hoarfrost_v1':
        if role=='cover':return travel(i/103),0.
        if role=='inner':return 1.,flow(i/192)
        return travel(i/172),travel((i-68)/248)
    if name in solstice:
        if role=='cover':return travel(i/111),0.
        if role=='inner':return 1.,flow(i/198)
        return travel(i/172),travel((i-68)/248)
    if role=='cover':return travel(i/112),0.
    if name=='cymatics_v1' and role=='inner':return 1.,flow(i/193)
    if name=='cymatics_v1' and role=='phone':return travel(i/158),travel((i-78)/235)
    if role=='inner':return 1.,flow(i/201)
    if name in materials:return travel(i/158),travel((i-78)/242)
    # No still frame or gate switch anywhere in the portrait timeline.
    if name in ('beyond_v1','leviathan_v1'):return travel(i/151),travel((i-81)/239)
    if name in ('domino_v1','cascade_v1'):return travel(i/159),travel((i-78)/242)
    if name=='kinetic_v1':return travel(i/136),travel((i-95)/225)
    if name=='magnetism_v1':return travel(i/165),travel((i-58)/262)
    if name=='resonance_1':return travel(i/168),travel((i-73)/247)
    if name=='resonance_v2':return travel(i/155),travel((i-91)/229)
    return travel(i/146),travel((i-72)/248)
def render(name):
    prog,ms,draw=program(name)
    paired=name in solstice or name in materials or name in ('kinetic_v1','infinity_v1','cascade_v1','domino_v1','beyond_v1','leviathan_v1')
    for role in (('cover','inner','phone') if paired else ('phone',)):
        w,h,n=(2256,2504,210) if role=='inner' else (1080,2520,120 if role=='cover' else 330)
        suffix=role if paired else 'continuous'
        dst=out/(name+'_'+suffix+'.mp4')
        fb=ctx.simple_framebuffer((w,h),components=4,samples=4 if ms else 0)
        rgb=ctx.simple_framebuffer((w,h),components=4) if ms else fb
        if ms:ctx.enable(gl.DEPTH_TEST)
        else:ctx.disable(gl.DEPTH_TEST)
        # Encode a fresh reference at rest so fine textures can settle.
        end_frame={'cover':112,'inner':201,'phone':321}
        if name in solstice:end_frame.update(cover=111,inner=198,phone=316)
        if name=='hoarfrost_v1':end_frame.update(cover=103,inner=192,phone=316)
        if name=='noel_v2':end_frame.update(cover=106,inner=194,phone=314)
        if name=='cymatics_v1':end_frame.update(inner=193,phone=313)
        keyframe=['-force_key_frames',f'expr:eq(n,{end_frame[role]})'] if name in materials or name in solstice else []
        proc=sp.Popen([ff,'-v','error','-y','-f','rawvideo','-pix_fmt','rgb24','-s',f'{w}x{h}','-r','60','-i','-',
            '-filter_threads','3','-vf','scale=out_color_matrix=bt709:flags=accurate_rnd+full_chroma_int,format=yuv420p,setsar=1',
            '-an','-c:v','libx264','-preset','fast','-crf','18' if paired else '17','-threads','6','-maxrate','52M' if name in winter+duo else '44M' if name in four else '60M' if name in comparison else '45M' if name in orbital+('noel_v2','hoarfrost_v1') else '32M' if name in materials else '26M' if paired else '35M','-bufsize','32M' if paired and name not in winter+duo+comparison+four else '52M',
            *keyframe,
            '-g','330' if name in winter+duo+four+comparison+orbital+('noel_v2','hoarfrost_v1') else '120','-bf','0','-colorspace','bt709','-color_primaries','bt709','-color_trc','bt709','-movflags','+faststart',dst],stdin=sp.PIPE)
        try:
            for i in range(n):
                fb.use();fb.clear(0,0,0,1,depth=1.)
                prog['size'].value=(w,h)
                prog['grow'].value,prog['unfold'].value=pose(name,role,i)
                if name=='eclipse_v1':
                    prog['shutter'].value=tuple(.21*(a-b) for a,b in zip(pose(name,role,i+1),pose(name,role,i)))
                if name in winter:
                    step=.31 if name=='abyss_v1' else .23
                    draw.motion=[pose(name,role,max(i+j,0.)) for j in (-step,0,step)]
                draw()
                if ms:ctx.copy_framebuffer(rgb,fb)
                proc.stdin.write(rgb.read(components=3,alignment=1))
        finally:
            proc.stdin.close();code=proc.wait()
            fb.release()
            if ms:rgb.release()
        if code:raise RuntimeError('encode failed')
        print(dst,dst.stat().st_size,flush=True)
    if paired:
        def file(s):return out/(name+'_'+s)
        sp.run([ff,'-v','error','-y','-sseof','-0.05','-i',file('cover.mp4'),'-sseof','-0.05','-i',file('inner.mp4'),
          '-filter_complex','[0]scale=300:700:flags=lanczos,pad=318:700:0:0:black[c];[1]scale=630:700:flags=lanczos[i];[c][i]hstack=inputs=2,setsar=1',
          '-frames:v','1','-q:v','2','-pix_fmt','yuvj444p',file('thumb.jpg')],check=True)
        sp.run([ff,'-v','error','-y','-sseof','-0.05','-i',file('phone.mp4'),'-vf','scale=540:1260:flags=lanczos','-q:v','2','-frames:v','1',file('phone.jpg')],check=True)
if __name__=='__main__':
    for name in sys.argv[2:]:render(name)