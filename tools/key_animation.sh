#!/usr/bin/env bash
# Détoure le fond vert d'une vidéo générée et produit, dans art/preview/ :
#   <humeur>.gif      fond transparent, 360 px : importable dans l'application
#   <humeur>-hd.webp  fond transparent, 720 px
# Usage : tools/key_animation.sh art/videos/<humeur>.mp4   (ffmpeg et ImageMagick requis)
set -euo pipefail

video="$1"
mood="$(basename "${video%.*}")"
out="$(dirname "$0")/../art/preview"
ffmpeg="$(command -v ffmpeg || find "${LOCALAPPDATA:-.}/Microsoft/WinGet" -name ffmpeg.exe | head -1)"
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
if command -v cygpath >/dev/null; then tmp="$(cygpath -m "$tmp")"; fi
mkdir -p "$out"

# 6 images par seconde, soit 30 images pour 5 s. Le despill retire le reflet vert des bords.
"$ffmpeg" -v error -i "$video" \
    -vf "fps=6,chromakey=0x00FF00:0.16:0.06,despill=type=green,scale=720:720:flags=lanczos,format=rgba" \
    "$tmp/%03d.png"

magick -dispose Background -delay 1x6 "$tmp"/*.png -loop 0 -quality 90 "$out/$mood-hd.webp"
magick -dispose Background -delay 17 "$tmp"/*.png -resize 360x360 -channel A -threshold 50% +channel \
    -loop 0 "$out/$mood.gif"
ls -l "$out"
