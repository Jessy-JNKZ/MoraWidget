#!/usr/bin/env bash
# Intègre à l'application les vidéos sur fond vert de art/videos/ (ffmpeg et
# ImageMagick requis). Usage (Git Bash, depuis la racine) :
#   bash tools/build_animations.sh [humeur...]   (toutes par défaut)
#
# Pour chaque <humeur>.mp4 : détourage, recadrage sur Mora, puis
#   - widget : 50 images (10 par seconde) de 288 px au plus, soit ~16 Mo en mémoire,
#     et le ViewFlipper layout/avatar_<humeur>.xml. « repos » est à l'essai en
#     haute définition : 30 images (6 par seconde) de 576 px, soit ~35 Mo ;
#   - application : assets/mora-<humeur>.webp, animé à 10 images/s, 480 px au plus.
# La cadence du widget doit correspondre à frameMs dans Animations.kt.
set -euo pipefail

APP_FPS=10
ASSETS=app/src/main/assets
DRAWABLE=app/src/main/res/drawable-nodpi
LAYOUT=app/src/main/res/layout

ffmpeg="$(command -v ffmpeg || find "${LOCALAPPDATA:-.}/Microsoft/WinGet" -name ffmpeg.exe | head -1)"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
command -v cygpath >/dev/null && work=$(cygpath -m "$work")

# Détoure la vidéo $video vers le dossier $2, à $1 images par seconde et à
# $3 px avant recadrage.
extract() {
    mkdir -p "$2"

    # Les poses dessinées tournées vers la gauche sont mises en miroir : Mora
    # regarde toujours vers la droite, là où le widget affiche le texte.
    local flip="" box
    case "$mood" in jeu|travail) flip="hflip," ;; esac

    # Le despill retire le reflet vert des bords.
    "$ffmpeg" -v error -i "$video" \
        -vf "${flip}fps=$1,chromakey=0x00FF00:0.16:0.06,despill=type=green,scale=$3:$3:flags=lanczos,format=rgba" \
        -frames:v $((5 * $1)) "$2/%02d.png"

    # Cadre commun à toutes les images, pour que Mora ne saute pas pendant la boucle.
    box=$(magick "$2"/*.png -background none -flatten -channel A -threshold 20% +channel -format "%@" info:)
    magick mogrify -crop "$box" +repage "$2/*.png"
}

# Le réveil ne se joue qu'une fois. Sa vidéo boucle (elle se rendort puis
# rebâille) : on la fait commencer endormie et finir les yeux frottés.
reorder_waking() {
    mkdir "$1/ordre"
    local i=0 f
    for f in $(seq -w 24 50) $(seq -w 1 23); do
        i=$((i + 1))
        cp "$1/$f.png" "$1/ordre/$(printf %02d "$i").png"
    done
    rm "$1"/*.png
    mv "$1"/ordre/*.png "$1"
    rmdir "$1/ordre"
}

# Un bloc du ViewFlipper montrant le drawable $1.
image_view() {
    echo '    <ImageView'
    echo '        android:layout_width="match_parent"'
    echo '        android:layout_height="match_parent"'
    echo '        android:contentDescription="@string/mora"'
    echo '        android:scaleType="fitCenter"'
    echo "        android:src=\"@drawable/$1\" />"
}

if [ $# -eq 0 ]; then
    for video in art/videos/*.mp4; do set -- "$@" "$(basename "${video%.*}")"; done
fi

for mood in "$@"; do
    video="art/videos/$mood.mp4"
    case "$mood" in
        repos) fps=6 size=576 ;;
        *) fps=$APP_FPS size=288 ;;
    esac
    app="$work/$mood-app"
    extract $APP_FPS "$app" 720
    tmp=$app
    if [ "$size" -gt 288 ]; then
        tmp="$work/$mood-widget"
        extract "$fps" "$tmp" 1440
    fi

    # hold : répétitions de la dernière image, pour que la boucle ne reparte pas
    # avant que le widget passe à l'animation suivante.
    hold=0
    if [ "$mood" = reveil ]; then
        reorder_waking "$app"
        hold=20
    fi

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
        echo "    android:flipInterval=\"$((1000 / fps))\">"
    } > "$xml"

    n=0
    for frame in "$tmp"/*.png; do
        name=$(printf "mora_%s_%02d" "$mood" "$n")
        magick "$frame" -resize "${size}x$size" -quality 85 -define webp:alpha-quality=90 "$DRAWABLE/$name.webp"
        image_view "$name" >> "$xml"
        n=$((n + 1))
    done
    for ((i = 0; i < hold; i++)); do image_view "$name" >> "$xml"; done
    echo '</ViewFlipper>' >> "$xml"

    magick -dispose Background -delay 1x$APP_FPS "$app"/*.png -resize 480x480 -loop 0 \
        -quality 75 -define webp:alpha-quality=85 "$ASSETS/mora-$mood.webp"
    echo "$mood : $n images de $size px à $fps images/s"
done
