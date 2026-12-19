#!/usr/bin/env bash
# Intègre à l'application les vidéos sur fond vert de art/videos/ (ffmpeg et
# ImageMagick requis). Usage (Git Bash, depuis la racine) : bash tools/build_animations.sh
#
# Pour chaque <humeur>.mp4 : détourage, recadrage sur Mora, puis
#   - widget : 50 images (10 par seconde) de 288 px au plus, soit ~16 Mo en mémoire,
#     et le ViewFlipper layout/avatar_<humeur>.xml ;
#   - application : assets/mora-<humeur>.webp, animé, de 480 px au plus.
set -euo pipefail

FPS=10
INTERVAL_MS=$((1000 / FPS))
ASSETS=app/src/main/assets
DRAWABLE=app/src/main/res/drawable-nodpi
LAYOUT=app/src/main/res/layout

ffmpeg="$(command -v ffmpeg || find "${LOCALAPPDATA:-.}/Microsoft/WinGet" -name ffmpeg.exe | head -1)"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
command -v cygpath >/dev/null && work=$(cygpath -m "$work")

for video in art/videos/*.mp4; do
    mood=$(basename "${video%.*}")
    tmp="$work/$mood"
    mkdir -p "$tmp"

    # Les poses dessinées tournées vers la gauche sont mises en miroir : Mora
    # regarde toujours vers la droite, là où le widget affiche le texte.
    flip=""
    case "$mood" in jeu|travail) flip="hflip," ;; esac

    # Le despill retire le reflet vert des bords.
    "$ffmpeg" -v error -i "$video" \
        -vf "${flip}fps=$FPS,chromakey=0x00FF00:0.16:0.06,despill=type=green,scale=720:720:flags=lanczos,format=rgba" \
        -frames:v $((5 * FPS)) "$tmp/%02d.png"

    # Cadre commun à toutes les images, pour que Mora ne saute pas pendant la boucle.
    box=$(magick "$tmp"/*.png -background none -flatten -channel A -threshold 20% +channel -format "%@" info:)
    magick mogrify -crop "$box" +repage "$tmp/*.png"

    rm -f "$DRAWABLE/mora_${mood}_"*.webp
    xml="$LAYOUT/avatar_$mood.xml"
    {
        echo '<?xml version="1.0" encoding="utf-8"?>'
        echo '<!-- Généré par tools/build_animations.sh : ne pas modifier à la main. -->'
        echo '<ViewFlipper xmlns:android="http://schemas.android.com/apk/res/android"'
        echo '    android:id="@+id/mora_flipper"'
        echo '    android:layout_width="match_parent"'
        echo '    android:layout_height="match_parent"'
        echo '    android:autoStart="true"'
        echo "    android:flipInterval=\"$INTERVAL_MS\">"
    } > "$xml"

    n=0
    for frame in "$tmp"/*.png; do
        name=$(printf "mora_%s_%02d" "$mood" "$n")
        magick "$frame" -resize 288x288 -quality 80 -define webp:alpha-quality=90 "$DRAWABLE/$name.webp"
        {
            echo '    <ImageView'
            echo '        android:layout_width="match_parent"'
            echo '        android:layout_height="match_parent"'
            echo '        android:contentDescription="@string/mora"'
            echo '        android:scaleType="fitCenter"'
            echo "        android:src=\"@drawable/$name\" />"
        } >> "$xml"
        n=$((n + 1))
    done
    echo '</ViewFlipper>' >> "$xml"

    magick -dispose Background -delay 1x$FPS "$tmp"/*.png -resize 480x480 -loop 0 \
        -quality 75 -define webp:alpha-quality=85 "$ASSETS/mora-$mood.webp"
    echo "$mood : $n images, cadre $box"
done
