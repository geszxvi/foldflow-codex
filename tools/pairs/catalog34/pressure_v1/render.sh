set -eo pipefail
mkdir -p collection
g++ -O3 -march=native -ffast-math -fopenmp pressure.cpp -l:libembree4.so.4 -o pressure
for role in cover inner phone; do
size=1080x2520
if [ "$role" = inner ]; then size=2256x2504; fi
./pressure "$role" | ffmpeg -loglevel error -y -f rawvideo -pix_fmt rgb24 -s "$size" -framerate 60 -i - -filter_threads 2 -vf scale=out_color_matrix=bt709:out_range=tv,format=yuv420p -an -c:v libx264 -threads 3 -preset veryfast -crf 16 -maxrate 32M -bufsize 40M -bf 0 -colorspace bt709 -color_primaries bt709 -color_trc bt709 -movflags +faststart collection/pressure_v1_$role.mp4
date
done
python ../../../../.agents/skills/fold-flow-wallpaper-studio/scripts/check.py collection pressure_v1
