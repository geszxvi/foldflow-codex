set -eo pipefail
mkdir -p collection
g++ -O3 -march=native -ffast-math -fopenmp canyon.cpp -o canyon
for role in cover inner phone; do
size=1080x2520
if [ "$role" = inner ]; then size=2256x2504; fi
./canyon "$role" | ffmpeg -loglevel error -y -f rawvideo -pix_fmt rgb24 -s "$size" -framerate 60 -i - -filter_threads 2 -vf scale=out_color_matrix=bt709:out_range=tv,format=yuv420p -an -c:v libx264 -threads 3 -preset veryfast -crf 14 -maxrate 40M -bufsize 55M -x264-params aq-mode=3:aq-strength=0.85 -bf 0 -colorspace bt709 -color_primaries bt709 -color_trc bt709 -movflags +faststart collection/canyon_v2_$role.mp4
date
done
python ../../../../.agents/skills/fold-flow-wallpaper-studio/scripts/check.py collection canyon_v2
