# Sivam backend (Cloudflare, "Personal Stuff" account)

Worker `sivam-api` + D1 `sivam-walls` + Workers KV `sivam-images` (images). Free plan only: no R2, because R2 is usage-billed and needs a card. Free limits: 1 GB images (about 800 photos), 1,000 writes a day (about 500 uploads), 100,000 image reads a day; over a limit it errors, never bills. No user data is stored, only the wallpapers.

## Upload
Open `https://sivam-api.<your-subdomain>.workers.dev/admin`, enter the admin key once (kept in that browser).
- One photo: tap the box, pick it, set category and title, press Upload.
- Bulk: drop a whole batch (or pick many). Each gets the default category; change any before pressing "Upload all N".
- The page checks each photo (portrait, at least 720 x 1280), resizes to 2560 px and makes a 360 px thumbnail in the browser, then uploads one by one with progress. Failed ones stay in the list with the reason and can be retried.
- "Live in the app" lists everything: Hide takes one out of the app, Delete removes it for good.

Phones fetch the list when the app opens and in the morning job (list is cached 5 minutes at the edge).

## Deploy
1. Create D1 `sivam-walls`, run `schema.sql`. Put its id in `wrangler.toml`.
2. Create KV namespace `sivam-images`, put its id in `wrangler.toml`.
3. `wrangler secret put ADMIN_KEY` (long random string).
4. `wrangler deploy`.
5. Put the workers.dev URL in `app/.../Remote.kt` (`API`) and push: the next build talks to it.
