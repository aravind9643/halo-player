#!/bin/bash
# Test files for OldFormatsTest: made with the host's FFmpeg, or taken from FFmpeg's own test suite.
set -uo pipefail
out=$1; mkdir -p "$out"; cd "$out"
make() { # name, video options, audio options
  ffmpeg -v error -y -f lavfi -i "testsrc2=s=352x288:r=25" -f lavfi -i "sine=f=440:r=44100" -t 6 -pix_fmt yuv420p $2 $3 "$1" || { echo "cannot make $1"; rm -f "$1"; }
}
make v-wmv1.wmv "-c:v wmv1 -b:v 800k" "-c:a wmav1 -b:a 128k"
make v-wmv2.wmv "-c:v wmv2 -b:v 800k" "-c:a wmav2 -b:a 128k"
make v-divx3.avi "-c:v msmpeg4 -b:v 800k" "-c:a libmp3lame"
make v-msmpeg4v2.avi "-c:v msmpeg4v2 -b:v 800k" "-c:a adpcm_ms"
make v-xvid-bframes.avi "-c:v mpeg4 -vtag XVID -bf 2 -b:v 800k" "-c:a libmp3lame"
make v-flv1.flv "-c:v flv1 -b:v 800k" "-c:a libmp3lame"
make v-theora.ogv "-c:v libtheora -b:v 800k" "-c:a libvorbis"
make v-mjpeg.avi "-c:v mjpeg -q:v 5 -pix_fmt yuvj420p" "-c:a adpcm_ima_wav"
make v-h263.avi "-c:v h263 -b:v 800k" "-c:a pcm_s16le"
make v-rv10.rm "-c:v rv10 -b:v 800k" "-c:a ac3"
make v-rv20.rm "-c:v rv20 -b:v 800k" "-c:a ac3"
make v-svq1.mov "-c:v svq1 -pix_fmt yuv410p" "-c:a pcm_s16be"
make v-cinepak.avi "-c:v cinepak -s 160x120 -pix_fmt rgb24" "-c:a pcm_u8"
make v-prores.mov "-c:v prores_ks -pix_fmt yuv422p10le" "-c:a pcm_s24le"
make v-huffyuv.avi "-c:v huffyuv -s 176x144 -pix_fmt yuv422p" "-c:a pcm_s16le"
make v-ffv1.mkv "-c:v ffv1 -s 176x144" "-c:a flac"
make v-mpeg1.mpg "-c:v mpeg1video -b:v 1M" "-c:a mp2"
make v-mpeg2.vob "-c:v mpeg2video -b:v 2M -f vob" "-c:a ac3"
make v-h264.mkv "-c:v libx264 -preset veryfast" "-c:a aac"
F=https://fate-suite.ffmpeg.org
get() { curl -fsS --retry 3 -o "$1" "$F/$2" || { echo "cannot fetch $2"; rm -f "$1"; }; }
get v-rv30.rm real/rv30.rm
get v-rv40.rmvb real/spygames-2MB.rmvb
get v-svq3.mov svq3/Vertical400kbit.sorenson3.mov
get v-vp6a.flv flash-vp6/300x180-Scr-f8-056alpha.flv
get a-cook.rm real/ra_cook.rm
get a-ra288.rm real/ra_288.rm
get a-wmapro.wma wmapro/Beethovens_9th-1_small.wma
get a-wmavoice.wma wmavoice/streaming_CBR-19K.wma
tmp=$(mktemp -d)
curl -fsS --retry 3 -o "$tmp/wmv9.rcv" $F/vc1/SMM0005.rcv && ffmpeg -v error -y -i "$tmp/wmv9.rcv" -c copy -bsf:v "setts=pts=PTS/5:dts=DTS/5" v-wmv9.mkv
curl -fsS --retry 3 -o "$tmp/vc1.vc1" $F/vc1/SA10143.vc1 && ffmpeg -v error -y -fflags +genpts -r 25 -i "$tmp/vc1.vc1" -c copy v-vc1.mkv
find . -size 0 -delete; ls -l
for f in *; do echo "$f: $(ffprobe -v error -show_entries stream=codec_name:format=duration -of csv=p=0 "$f" | tr '\n' ' ')"; done
