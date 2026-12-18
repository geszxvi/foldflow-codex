"""NASA data sources for two original three-dimensional flybys. See README for credits."""
import os,hashlib
from pathlib import Path
import numpy as np
from PIL import Image
root=Path(os.environ.get('ORBIT_DATA',Path(__file__).parent/'data'))
assets={'ice.jpg':'https://images-assets.nasa.gov/image/PIA08417/PIA08417~orig.jpg',
        'rings.jpg':'https://images-assets.nasa.gov/image/PIA11142/PIA11142~orig.jpg',
        'land.jpg':'https://assets.science.nasa.gov/content/dam/science/esd/eo/images/bmng/bmng-base/july/world.200407.3x21600x10800.jpg',
        'vnight.jpg':'https://assets.science.nasa.gov/content/dam/science/esd/eo/images/imagerecords/144000/144898/BlackMarble_2016_3km.jpg',
        'cloud.tif':'https://raw.githubusercontent.com/voltura/voltura-worlds/main/assets/orbit/earth-clouds-8192.tif'}
def scene(ctx,name,source,vs):
    pg=ctx.program(vertex_shader=vs,fragment_shader=source('stellar.glsl')+source(name+'.frag'))
    vao=ctx.vertex_array(pg,[])
    noise=np.random.default_rng(4118).integers(0,256,(1024,1024,4),dtype='u1')
    textures=[ctx.texture((1024,1024),4,noise.tobytes())]
    textures[0].build_mipmaps()
    pg['randTex']=0
    def add(key,im,wrap=True):
        tx=ctx.texture(im.size,len(im.getbands()),im.tobytes())
        tx.repeat_x=wrap
        tx.repeat_y=False
        tx.build_mipmaps()
        tx.anisotropy=8
        pg[key]=len(textures)
        textures.append(tx)
    if name=='saturn_v2':
        add('moon',Image.open(root/'ice.jpg').crop((100,96,3700,1896)).convert('L'))
        # Median near the major axis preserves the narrow gaps of Cassini PIA11142.
        data=np.asarray(Image.open(root/'rings.jpg').crop((0,708,12126,732)))
        strip=np.median(data,axis=0).astype('u1')
        add('spectrum',Image.fromarray(np.tile(strip[None,:,:],(4,1,1))),False)
    else:
        Image.MAX_IMAGE_PIXELS=240000000
        def get(f,w,mode):
            target=root/(f+'.'+str(w)+'.png')
            if target.is_file():return Image.open(target)
            im=Image.open(root/f).convert(mode)
            if im.width!=w: im=im.resize((w,w//2),Image.Resampling.LANCZOS)
            im.save(target,compress_level=1)
            return im
        add('day',get('land.jpg',12288,'RGB'))
        add('cities',get('vnight.jpg',13500,'RGB'))
        add('weather',get('cloud.tif',8192,'L'))
    def draw():
        for i,t in enumerate(textures):t.use(i)
        vao.render(vertices=3)
    return pg,False,draw
if __name__=='__main__':
    from urllib.request import urlretrieve
    root.mkdir(exist_ok=True,parents=True)
    for f,url in assets.items():
        path=root/f
        if not path.exists():urlretrieve(url,path)
        print(f,hashlib.sha256(path.read_bytes()).hexdigest())