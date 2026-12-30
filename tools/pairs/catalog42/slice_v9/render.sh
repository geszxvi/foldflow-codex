set -eo pipefail
mkdir -p collection
g++ -O3 -march=native -ffast-math slice.cpp -o slice
g++ -O3 -march=native polish.cpp -o polish
for role in cover inner phone;do
size=1620x3780;w=1080;h=2520;n=120;rate=24M;buf=6M
if [ "$role" = inner ];then size=3384x3756;w=2256;h=2504;n=150;rate=30M;buf=8M;fi
if [ "$role" = phone ];then n=270;fi
./slice "$role" | ffmpeg -loglevel error -f rawvideo -pix_fmt rgb24 -s "$size" -framerate 60 -i - -filter_threads 1 -vf 'scale=iw*2/3:ih*2/3:flags=lanczos:out_color_matrix=bt709:out_range=tv,format=yuv420p' -threads 1 -f rawvideo - | ./polish $w $h $n | ffmpeg -loglevel error -y -f rawvideo -pix_fmt yuv420p -s ${w}x$h -framerate 60 -i - -an -c:v libx264 -threads 3 -preset veryfast -crf 16 -force_key_frames "expr:eq(n,$((n-8)))" -maxrate "$rate" -bufsize "$buf" -x264-params rc-lookahead=24 -bf 0 -refs 1 -colorspace bt709 -color_primaries bt709 -color_trc bt709 -movflags +faststart collection/slice_v9_$role.mp4
date
done
python check_motion.py collection slice_v9
