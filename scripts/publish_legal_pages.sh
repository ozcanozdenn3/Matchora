#!/bin/bash
# Publishes Matchora's public legal pages as real web pages. The API host serves HTML as plain text,
# so store listings link to these copies instead. The live API stays the source of the texts.
set -euo pipefail

PROJECT_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
API="${MATCHORA_API_URL:-https://rqtppytkoetwnjyfxulw.supabase.co/functions/v1/matchora-api}"
SITE="$PROJECT_ROOT/hosting/public"
PAGES="privacy terms deletion"

rm -rf "$SITE" && mkdir -p "$SITE"
for page in $PAGES; do
  curl --fail --silent --show-error --max-time 30 -o "$SITE/$page.html" "$API/$page"
  # A page that is not a complete document must never replace a published one.
  head -c 200 "$SITE/$page.html" | grep -qi '<!doctype html' && grep -q '</html>' "$SITE/$page.html" \
    || { echo "The $page page is not a complete HTML document; nothing was published." >&2; exit 1; }
done
cat > "$SITE/index.html" <<'HTML'
<!DOCTYPE html>
<html lang="tr">
<head>
  <meta charset="UTF-8">
  <meta name="viewport" content="width=device-width, initial-scale=1.0">
  <title>Matchora</title>
  <style>
    body { font-family: -apple-system, "Segoe UI", Roboto, Helvetica, Arial, sans-serif; max-width: 560px; margin: 0 auto; padding: 48px 24px; color: #0f172a; }
    h1 { font-size: 24px; margin: 0 0 24px; }
    a { display: block; padding: 14px 0; color: #c2410c; font-size: 17px; text-decoration: none; border-bottom: 1px solid #e2e8f0; }
  </style>
</head>
<body>
  <h1>Matchora</h1>
  <a href="privacy">Gizlilik Politikası · Privacy Policy</a>
  <a href="terms">Kullanım Koşulları · Terms of Use</a>
  <a href="deletion">Hesap ve Veri Silme · Account Deletion</a>
</body>
</html>
HTML

cd "$PROJECT_ROOT/hosting"
firebase deploy --only hosting --project matchora-c5ddc
