from pathlib import Path
import urllib.request as u, json, concurrent.futures as cf, sys
root=Path(__file__).parent
def get(url):
    return u.urlopen(u.Request(url,headers={'User-Agent':'FoldFlowStudio/1.0'}),timeout=70).read()
def fetch(p):
    asset,size,kind,ext=p.split(':')
    name=root/(asset+'_'+size+('_normal' if kind=='nor_gl' else '')+'.'+ext)
    if name.exists():return
    f=json.loads(get('https://api.polyhaven.com/files/'+asset))
    url=f[kind][size][ext]['url']
    data=get(url)
    name.write_bytes(data)
    print(asset,len(data))
if __name__=='__main__':
    with cf.ThreadPoolExecutor(5) as pool:list(pool.map(fetch,sys.argv[1:]))
