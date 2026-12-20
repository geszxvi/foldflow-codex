import bpy as b,pathlib
root=pathlib.Path(__file__).parent
i=b.data.images.load(str(root/'kloppenheim_06_puresky_8k.hdr'))
s=b.context.scene
s.view_settings.view_transform="AgX"
s.view_settings.look="AgX - Medium High Contrast"
s.render.image_settings.file_format='PNG'
i.save_render(str(root/'sky.png'))
