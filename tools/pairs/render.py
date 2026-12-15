"""Generate all release frames without a DCC application. Python 3 + ModernGL 5.13."""
from pathlib import Path
import moderngl as gl
import time,struct,sys,zlib
from concurrent.futures import ThreadPoolExecutor

base=Path(__file__).resolve().parent
out=Path(sys.argv[1])
out.mkdir(parents=True,exist_ok=True)
ctx=gl.create_standalone_context(require=430)
print(ctx.info['GL_RENDERER'],flush=True)
mode=sys.argv[2]
assert mode in ('resonance','magnetism','morphogenesis')
fullscreen="""#version 430
void main(){
    gl_Position=vec4((gl_VertexID==1?3.:-1.),(gl_VertexID==2?3.:-1.),0.,1.);
}"""
def program(vert,frag):
    source=frag.read_text(encoding='utf-8')
    if '--quick-inner' in sys.argv and frag.name=='magnetism.frag':
        source=source.replace('join=smoothstep(.02,.38,f);','join=smoothstep(0.,.38,f);')
        source=source.replace('field=smoothstep(.08,.98,f);','field=smoothstep(.04,.98,f);')
        source=source.replace('late=smoothstep(.014*i,','late=smoothstep(.006*i,')
    return ctx.program(vertex_shader=vert,fragment_shader=source)
gates={w:ctx.simple_framebuffer((w,2520),components=3) for w in (1080,2256)}
if mode=='resonance':
    import array
    cover=program(fullscreen,base.parent/'resonance'/'resonance.frag')
    cover_vao=ctx.vertex_array(cover,[])
    inner=program((base/'loop.vert').read_text(encoding='utf-8'),base/'loop.frag')
    faces=array.array('I')
    for j in range(896):
        for k in range(192):
            i=j*193+k
            faces.extend((i,i+193,i+194,i,i+194,i+1))
    inner_vao=ctx.vertex_array(inner,[],ctx.buffer(faces))
    multisample=ctx.simple_framebuffer((2256,2520),components=4,samples=4)
else:
    prog=program(fullscreen,base/(mode+'.frag'))
    vao=ctx.vertex_array(prog,[])
def chunk(tag,b):
    return struct.pack('>I',len(b))+tag+b+struct.pack('>I',zlib.crc32(tag+b))
def write(path,w,rgb):
    rows=b''.join(b'\x00'+rgb[i:i+3*w] for i in range(0,len(rgb),3*w))
    data=chunk(b'IHDR',struct.pack('>IIBBBBB',w,2520,8,2,0,0,0))
    path.with_suffix('.tmp').write_bytes(b'\x89PNG\r\n\x1a\n'+data+chunk(b'IDAT',zlib.compress(rows,1))+chunk(b'IEND',b''))
    path.with_suffix('.tmp').replace(path)
def travel(t):
    t=min(1.,max(0.,t))
    return t*t*(6.-8.*t+3.*t*t)
def flow(t):
    t=min(1.,max(0.,t))
    if mode=='morphogenesis' or '--quick-inner' in sys.argv:
        # Nonzero initial velocity, then the original soft landing.
        return .26*(1.-(1.-t)**4)+.74*travel(t)
    return .58*travel(t)+.42*t*t*(3.-2.*t)
start=time.monotonic()
with ThreadPoolExecutor(4) as pool:
    jobs=[]
    # Shared sample 119 on the full gate, sole source of both display holds.
    frames=[119,329,0,59,162,183,212,263]+list(range(330))
    seen=set()
    for i in frames:
        if i in seen or ('--quick-inner' in sys.argv and i<119): continue
        seen.add(i)
        path=out/('f_%03d.png'%i)
        if path.exists(): continue
        w=1080 if i<119 else 2256
        target=gates[w]
        if mode=='resonance' and i>119:
            multisample.use()
            multisample.clear(0,0,0,1,depth=1.)
            ctx.enable(gl.DEPTH_TEST)
            inner['size'].value=(w,2520)
            inner['unfold'].value=flow((i-119)/201.)
            inner_vao.render()
            ctx.copy_framebuffer(target,multisample)
            ctx.disable(gl.DEPTH_TEST)
        else:
            if mode=='resonance': prog,vao=cover,cover_vao
            target.use()
            prog['size'].value=(w,2520)
            prog['grow'].value=travel(i/112.)
            prog['unfold'].value=flow((i-119)/201.)
            vao.render(vertices=3)
        data=target.read(components=3,alignment=1)
        jobs.append(pool.submit(write,path,w,data))
        if len(jobs)>6: jobs.pop(0).result()
        if len(seen)%20==0 or len(seen)<=8: print(i,'elapsed',round(time.monotonic()-start,1),flush=True)
    for job in jobs: job.result()
print('Done',len(seen),flush=True)
