#!/usr/bin/env bash
# Régénère les images du widget à partir des GIF de l'app (ImageMagick requis).
# Usage (Git Bash, depuis la racine du projet) : bash tools/extract_frames.sh
#
# Les GIF font 60 images sur 5 s : on en garde une sur deux (30 images, 167 ms
# chacune) en 288x288, soit ~10 Mo en mémoire par animation. Le fondu radial
# est appliqué ici, une fois pour toutes, et non à l'exécution.
set -euo pipefail

SIZE=288
STEP=2
INTERVAL_MS=167
ASSETS=app/src/main/assets
DRAWABLE=app/src/main/res/drawable-nodpi
LAYOUT=app/src/main/res/layout

tmp=$(mktemp -d)
# Git Bash : ImageMagick ne comprend pas les chemins /tmp préfixés par "png32:".
command -v cygpath >/dev/null && tmp=$(cygpath -m "$tmp")
trap 'rm -rf "$tmp"' EXIT
mkdir -p "$DRAWABLE"

# Masque : opaque jusqu'à 62 % du rayon, puis fondu jusqu'à la transparence.
magick -size ${SIZE}x${SIZE} xc:white -alpha set -channel A \
    -fx "rr=hypot(i-(w-1)/2,j-(h-1)/2)/(w/2); rr<0.62?1:(rr>1?0:(1-rr)/0.38)" \
    +channel "png32:$tmp/mask.png"

for state in idle travail celebration reveil creation; do
    magick "$ASSETS/mora-$state.gif" -coalesce "png32:$tmp/$state-%03d.png"
    total=$(ls "$tmp/$state-"*.png | wc -l)
    xml="$LAYOUT/avatar_$state.xml"
    {
        echo '<?xml version="1.0" encoding="utf-8"?>'
        echo '<!-- Généré par tools/extract_frames.sh : ne pas modifier à la main. -->'
        echo '<ViewFlipper xmlns:android="http://schemas.android.com/apk/res/android"'
        echo '    android:id="@+id/mora_flipper"'
        echo '    android:layout_width="match_parent"'
        echo '    android:layout_height="match_parent"'
        echo '    android:autoStart="true"'
        echo "    android:flipInterval=\"$INTERVAL_MS\">"
    } > "$xml"

    n=0
    for ((i = 0; i < total; i += STEP)); do
        name=$(printf "mora_%s_%02d" "$state" "$n")
        magick "$tmp/$(printf '%s-%03d.png' "$state" "$i")" -resize ${SIZE}x${SIZE} \
            "$tmp/mask.png" -compose DstIn -composite \
            -quality 85 -define webp:alpha-quality=90 "$DRAWABLE/$name.webp"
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
    echo "$state : $total images -> $n"
done
