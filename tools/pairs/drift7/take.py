"""Generate a single continuous take, with one shared timestamp for the two Fold roles."""
from pathlib import Path
import json,sys
root=Path(__file__).parent
phone=sys.argv[1]=='phone'
assert sys.argv[1] in ('fold','phone')
frames=list(range(1,317)) if phone else list(range(-1,-113,-1))+list(range(113,317))
take=dict(folder=sys.argv[1]+'7',frames=frames,size=[1080 if phone else 2256,2520],
          samples=8,phone=phone,rebuild='--build' in sys.argv)
(root/'take.json').write_text(json.dumps(take))
