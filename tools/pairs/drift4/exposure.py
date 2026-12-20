import bpy as b,pathlib,numpy as np
root=pathlib.Path(__file__).parent
i=b.data.images.load(str(root/'stierberg_sunrise_16k.hdr'))
w,h=i.size
x=np.empty(w*h*4,'f4')
i.pixels.foreach_get(x)
base=x.reshape(h,w,4)[h//2-512:h//2+1536].copy()
print(w,h,np.quantile(base[512:700:5,::6,0],[.025,.10,.5,.75,.9,.99]))
del x
b.data.images.remove(i)
t=b.data.images.new("Forest",width=w,height=2048,float_buffer=True)
t.pixels.foreach_set(base.ravel())
s=b.context.scene
s.view_settings.view_transform="AgX"
s.view_settings.look="AgX - Medium High Contrast"
s.render.image_settings.file_format='PNG'
t.save_render(str(root/'forest.png'))
t.scale(3072,384)
t.save_render(str(root/'tree.png'))
