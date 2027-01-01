#!/bin/sh
# Fetches the letter shapes gen.py draws printed and pressed stamps with. All from Google Fonts, SIL Open Font License 1.1.
cd "$(dirname "$0")" && mkdir -p fonts && cd fonts
for f in anonymouspro/AnonymousPro-Regular archivonarrow/ArchivoNarrow%5Bwght%5D b612mono/B612Mono-Regular barlow/Barlow-Regular barlowcondensed/BarlowCondensed-Medium \
  cousine/Cousine-Regular dotgothic16/DotGothic16-Regular ibmplexmono/IBMPlexMono-Regular inconsolata/Inconsolata%5Bwdth,wght%5D novamono/NovaMono oxanium/Oxanium%5Bwght%5D \
  ptmono/PTM55FT saira/Saira%5Bwdth,wght%5D spacemono/SpaceMono-Regular; do
  curl -sSfL -o "$(basename "${f%%%*}").ttf" "https://raw.githubusercontent.com/google/fonts/main/ofl/$f.ttf"
done
