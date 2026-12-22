#!/bin/sh
# Runs inside the shared android-derleme container (~/projects/derleme-ortami). Builds every generated asset under app/src/main/assets:
#   s60/icons/   Nokia Ovi SVGs -> 40px PNG            (scripts/s60-icons.map)
#   se/icons/    Sony Ericsson firmware PNGs, copied   (scripts/se-icons.map, value = file-name prefix)
#   se/themes/   real Sony Ericsson themes (Theme.xml + images, Flash dropped) (scripts/se-themes.map)
#                plus our own themes from skins/se/<id>/ (SVG files rendered to PNG)
#   n95/icons/   our own N95 icons, skins/n95/icons/*.svg -> 88px PNG (scripts/n95-icons.map)
#   n95/fonts/   the N95 interface's narrow font (Fira Sans Condensed, SIL Open Font License)
#   maemo/<id>/  our Maemo wallpapers from skins/maemo/<id>/
set -e
# The GitHub build replaces /src with the checkout path in this file, so it may appear only once in a path.
APP=/src/app
MAIN=src/main
ASSETS=$APP/$MAIN/assets
# Third-party icon packs (not in the repo, see README "Building"). Without them the build still works:
# menus use the apps' own Android icons and only our own SE themes (W810i, K750) are included.
OVI=/samples/nokia_ovi_2009_icons
SE=/samples/sony_ericsson_2004_2009_iconpack_by_jankeza121_dkws9kx
TMP=$(mktemp)

# --- Nokia S60 icons. The Ovi SVGs use xlink:href without declaring the namespace, so patch a temp copy.
OUT=$ASSETS/s60/icons
SIZE=${SIZE:-40}
rm -rf "$OUT"; mkdir -p "$OUT"
[ -d "$OVI" ] || echo "no Nokia icon pack in samples/: S60 / Maemo use the apps' own icons"
[ -d "$OVI" ] && grep -v '^#' /src/scripts/s60-icons.map | grep '=' | while IFS='=' read -r key name; do
  sed 's#<svg #<svg xmlns:xlink="http://www.w3.org/1999/xlink" #' "$OVI/$name.svg" | grep -v '<!DOCTYPE' > "$TMP"
  rsvg-convert -a -w $SIZE -h $SIZE "$TMP" -o "$OUT/$key.png"
done
echo "s60 icons: $(ls "$OUT" | wc -l)"

# --- Nokia N95: our own icons and the font. 88px: the menu draws them at 42, the multimedia menu at up to 58.
OUT=$ASSETS/n95
rm -rf "$OUT"; mkdir -p "$OUT/icons" "$OUT/fonts"
grep -v '^#' /src/scripts/n95-icons.map | grep '=' | while IFS='=' read -r key name; do
  rsvg-convert -a -w 88 -h 88 "/src/skins/n95/icons/$name.svg" -o "$OUT/icons/$key.png"
done
cp /src/skins/n95/fonts/* "$OUT/fonts/"
echo "n95 icons: $(ls "$OUT/icons" | wc -l)"

# --- Sony Ericsson icons (exact file names carry a "(E6xx)" resource id, so match by prefix)
OUT=$ASSETS/se/icons
rm -rf "$OUT"; mkdir -p "$OUT"
[ -d "$SE" ] || echo "no Sony Ericsson icon pack in samples/: SE uses the apps' own icons, only our own themes"
[ -d "$SE" ] && grep -v '^#' /src/scripts/se-icons.map | grep '=' | while IFS='=' read -r key prefix; do
  f=$(ls "$SE/$prefix"* 2>/dev/null | head -1)
  [ -n "$f" ] || { echo "missing SE icon: $prefix" >&2; exit 1; }
  cp "$f" "$OUT/$key.png"
done
echo "se icons: $(ls "$OUT" | wc -l)"

# --- Sony Ericsson themes
OUT=$ASSETS/se/themes
rm -rf "$OUT"; mkdir -p "$OUT"
[ -d "$SE" ] && grep -v '^#' /src/scripts/se-themes.map | grep '=' | while IFS='=' read -r id dir; do
  mkdir -p "$OUT/$id"
  find "$SE/$dir" -maxdepth 1 -type f ! -iname '*.swf' -exec cp {} "$OUT/$id/" \;
done
for d in /src/skins/se/*/; do
  id=$(basename "$d"); mkdir -p "$OUT/$id"
  for f in "$d"*; do
    case "$f" in
      *.svg) rsvg-convert "$f" -o "$OUT/$id/$(basename "${f%.svg}").png" ;;
      *) cp "$f" "$OUT/$id/" ;;
    esac
  done
done
echo "se themes: $(ls "$OUT" | tr '\n' ' ')"

# --- Maemo skins: our own artwork in skins/maemo/<id>/ (SVG rendered to PNG)
OUT=$ASSETS/maemo
rm -rf "$OUT"; mkdir -p "$OUT"
for d in /src/skins/maemo/*/; do
  id=$(basename "$d"); mkdir -p "$OUT/$id"
  for f in "$d"*.svg; do rsvg-convert "$f" -o "$OUT/$id/$(basename "${f%.svg}").png"; done
done
echo "maemo skins: $(ls "$OUT" | tr '\n' ' ')"
rm -f "$TMP"
