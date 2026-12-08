#!/usr/bin/env bash
# Construit docs/FICHE_REVISION.pdf à partir de docs/FICHE_REVISION.md (Markdown -> HTML -> PDF).
# Prérequis : Node (npx) et Google Chrome ou Microsoft Edge.
set -e
cd "$(dirname "$0")/../docs"

CHROME="${CHROME:-}"
for c in "/c/Program Files/Google/Chrome/Application/chrome.exe" "/c/Program Files (x86)/Microsoft/Edge/Application/msedge.exe" google-chrome chromium; do
  [ -z "$CHROME" ] && { [ -x "$c" ] || command -v "$c" >/dev/null 2>&1; } && CHROME="$c"
done
[ -n "$CHROME" ] || { echo "Chrome ou Edge introuvable (variable CHROME)"; exit 1; }

npx --yes marked@12 -i FICHE_REVISION.md -o _fiche_corps.html --gfm
cat > _fiche.html <<HTML
<!doctype html><html lang="fr"><head><meta charset="utf-8"><title>Nabd : fiche de révision</title>
<style>
@page { size: A4; margin: 16mm 14mm; }
body { font: 10.5pt/1.5 "Segoe UI", Arial, sans-serif; color: #0c2233; }
h1 { font-size: 24pt; color: #0b7f8f; border-bottom: 3px solid #0b7f8f; padding-bottom: 6px; }
h2 { font-size: 16pt; color: #0a2535; margin-top: 26px; border-bottom: 1px solid #c6d5de; padding-bottom: 4px; break-after: avoid; }
h3 { font-size: 12.5pt; color: #0b7f8f; margin-top: 18px; break-after: avoid; }
table { border-collapse: collapse; width: 100%; margin: 8px 0 12px; font-size: 9pt; break-inside: auto; }
tr { break-inside: avoid; }
th { background: #e3f4f6; text-align: left; }
th, td { border: 1px solid #c6d5de; padding: 4px 6px; vertical-align: top; }
code { background: #f2f6f8; padding: 1px 4px; border-radius: 3px; font-size: 9pt; }
pre { background: #f2f6f8; padding: 8px; border-radius: 6px; overflow: hidden; white-space: pre-wrap; }
blockquote { margin: 10px 0; padding: 6px 12px; background: #fdf1d9; border-left: 4px solid #a8690a; }
img { max-width: 100%; max-height: 230mm; display: block; margin: 8px auto; break-inside: avoid; }
hr { border: 0; border-top: 1px solid #c6d5de; margin: 16px 0; }
</style></head><body>
HTML
cat _fiche_corps.html >> _fiche.html
echo "</body></html>" >> _fiche.html

"$CHROME" --headless --disable-gpu --no-pdf-header-footer --print-to-pdf="$(pwd -W 2>/dev/null || pwd)/FICHE_REVISION.pdf" "file:///$(pwd -W 2>/dev/null || pwd)/_fiche.html" >/dev/null 2>&1
rm -f _fiche_corps.html _fiche.html
echo "PDF : docs/FICHE_REVISION.pdf"
