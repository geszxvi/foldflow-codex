set -eo pipefail
mkdir -p collection
g++ -O3 -march=native -ffast-math slice.cpp -o slice
for role in cover inner phone; do
size=1620x3780
if [ "$role" = inner ]; then size=3384x3756; fi
./slice "$role" | ffmpeg -loglevel error -y -f rawvideo -pix_fmt rgb24 -s "$size" -framerate 60 -i - -filter_threads 2 -vf scale=iw*2/3:ih*2/3:flags=lanczos:out_color_matrix=bt709:out_range=tv,format=yuv420p -an -c:v libx264 -threads 3 -preset veryfast -crf 16 -maxrate 42M -bufsize 52M -bf 0 -colorspace bt709 -color_primaries bt709 -color_trc bt709 -movflags +faststart collection/slice_v4_$role.mp4
date
done
python ../../../../.agents/skills/fold-flow-wallpaper-studio/scripts/check.py collection slice_v4
set -eo pipefail
g++ -O3 -march=native polish.cpp -o polish
mkdir -p finished
for role in cover inner phone;do
 f=slice_v4_$role.mp4
 w=1080;h=2520
 if [ "$role" = inner ];then w=2256;h=2504;fi
 ffmpeg -threads 2 -v error -xerror -i collection/$f -pix_fmt yuv420p -f rawvideo - | ./polish $w $h | ffmpeg -loglevel error -y -f rawvideo -pix_fmt yuv420p -s ${w}x$h -framerate 60 -i - -an -c:v libx264 -threads 3 -preset veryfast -crf 15 -maxrate 42M -bufsize 52M -bf 0 -colorspace bt709 -color_primaries bt709 -color_trc bt709 -movflags +faststart finished/$f
 echo $role
done
python ../../../../.agents/skills/fold-flow-wallpaper-studio/scripts/check.py finished slice_v4
cp finished/*.mp4 collection/
