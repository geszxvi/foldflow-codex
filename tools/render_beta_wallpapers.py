"""Generate the three original procedural pairs; no external artwork or Blender required."""
import argparse, pathlib, subprocess, json, os
import moderngl
from PIL import Image
import numpy as np

ROOT = pathlib.Path(__file__).resolve().parents[1]
OUT = ROOT / "app/src/main/assets/foldflow_beta"
OUT.mkdir(parents=True, exist_ok=True)
IDS = ["beta_liquid_chrome_2", "beta_silk_flow_2", "beta_ribbon_bloom_2"]
ctx = moderngl.create_standalone_context(backend="egl", require=330)
prog = ctx.program(vertex_shader="""#version 330
in vec2 pos;
void main(){gl_Position=vec4(pos,0.,1.);}""",
                   fragment_shader=(ROOT/"tools/beta_wallpapers.frag").read_text())
vbo = ctx.buffer(np.array([-1,-1,1,-1,-1,1,1,1], dtype="f4").tobytes())
vao = ctx.simple_vertex_array(prog, vbo, "pos")
def frames(w,h,scene,us):
    tex=ctx.texture((w,h),4); fbo=ctx.framebuffer(color_attachments=[tex])
    try:
        fbo.use(); ctx.viewport=(0,0,w,h); prog["res"].value=(w,h); prog["scene"].value=scene; prog["pixelScale"].value=1260.0
        for u in us:
            prog["story"].value=float(u)
            vao.render(moderngl.TRIANGLE_STRIP)
            yield np.frombuffer(fbo.read(components=3,alignment=1),np.uint8).reshape(h,w,3)[::-1].copy()
    finally: fbo.release(); tex.release()

def encode(path,w,h,images):
    cmd=["ffmpeg","-hide_banner","-loglevel","error","-y","-f","rawvideo","-pix_fmt","rgb24","-s",f"{w}x{h}","-r","60","-i","-","-an","-c:v","libx264","-preset","fast","-crf","18","-threads","2","-pix_fmt","yuv420p","-movflags","+faststart",str(path)]
    proc=subprocess.Popen(cmd,stdin=subprocess.PIPE)
    count=0; first=last=None
    try:
        for img in images:
            if first is None: first=img.copy()
            proc.stdin.write(img.tobytes()); last=img; count+=1
    finally:
        proc.stdin.close()
        if proc.wait()!=0: raise RuntimeError(f"encode failed {path}")
    meta=json.loads(subprocess.check_output(["ffprobe","-v","error","-select_streams","v:0","-show_entries","stream=width,height,nb_frames,r_frame_rate,codec_name","-of","json",str(path)]))["streams"][0]
    assert (meta["width"],meta["height"],int(meta["nb_frames"]),meta["r_frame_rate"],meta["codec_name"])==(w,h,count,"60/1","h264"),meta
    return first,last

for i,name in enumerate(IDS):
    print("Rendering",name,flush=True)
    first,cover=encode(OUT/(name+"_cover.mp4"),1080,2520,frames(1080,2520,i,np.linspace(0,1,145)))
    seam,inner=encode(OUT/(name+"_inner.mp4"),2256,2504,frames(2256,2504,i,np.linspace(1,2,181)))
    diff=np.abs(cover[8:-8].astype("int16")-seam[:,588:-588].astype("int16"))
    assert diff.mean()<.15, f"seam mismatch {diff.mean()}"
    print(f"{name}: seam mean absolute pixel difference {diff.mean():.6f}",flush=True)
    # A phone version mirrors the original collection convention: cover + center of inner.
    # Normalize the 16-pixel height difference by padding, not by stretching the scene.
    subprocess.run(["ffmpeg","-hide_banner","-loglevel","error","-y","-i",str(OUT/(name+"_cover.mp4")),"-i",str(OUT/(name+"_inner.mp4")),"-filter_complex","[0:v]setsar=1[c];[1:v]crop=1080:2504:588:0,pad=1080:2520:0:8,trim=start_frame=1,setpts=PTS-STARTPTS,setsar=1[i];[c][i]concat=n=2:v=1:a=0[v]","-map","[v]","-c:v","libx264","-preset","fast","-crf","19","-threads","2","-pix_fmt","yuv420p","-movflags","+faststart",str(OUT/(name+"_phone.mp4"))],check=True)
    cv=Image.fromarray(cover); iv=Image.fromarray(inner)
    cv.thumbnail((300,700),Image.Resampling.LANCZOS); iv.thumbnail((630,700),Image.Resampling.LANCZOS)
    thumb=Image.new("RGB",(948,700),"black")
    thumb.paste(cv,(0,(700-cv.height)//2)); thumb.paste(iv,(318,(700-iv.height)//2))
    thumb.save(OUT/(name+"_thumb.jpg"),quality=94,subsampling=0)
    Image.fromarray(np.pad(inner[:,588:-588],((8,8),(0,0),(0,0)))).resize((540,1260),Image.Resampling.LANCZOS).save(OUT/(name+"_phone.jpg"),quality=92)
print("All three pairs rendered and validated.",flush=True)
