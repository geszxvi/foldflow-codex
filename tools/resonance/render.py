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
prog=ctx.program(vertex_shader="""#version 430
void main(){
    gl_Position=vec4((gl_VertexID==1?3.:-1.),(gl_VertexID==2?3.:-1.),0.,1.);
}""",fragment_shader=(base/'resonance.frag').read_text(encoding='utf-8'))
vao=ctx.vertex_array(prog,[])
gates={w:ctx.simple_framebuffer((w,2520),components=3) for w in (1080,2256)}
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
    return .58*travel(t)+.42*t*t*(3.-2.*t)
start=time.monotonic()
with ThreadPoolExecutor(4) as pool:
    jobs=[]
    # Shared sample 119 on the full gate, sole source of both display holds.
    frames=[119,329,0,59,162,183,212,263]+list(range(330))
    seen=set()
    for i in frames:
        if i in seen: continue
        seen.add(i)
        path=out/('f_%03d.png'%i)
        if path.exists(): continue
        w=1080 if i<119 else 2256
        target=gates[w]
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
