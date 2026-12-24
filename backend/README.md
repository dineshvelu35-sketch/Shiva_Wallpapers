# Sivam backend (Cloudflare, "Personal Stuff" account)

Worker `sivam-api` + D1 `sivam-walls` + Workers KV `sivam-images` (images). Free plan only: no R2, because R2 is usage-billed and needs a card. Free limits: 1 GB images (about 800 photos), 1,000 writes a day (about 500 uploads), 100,000 image reads a day; over a limit it errors, never bills. No user data is stored, only the wallpapers.

## Uploads from users (anyone, reviewed by admin)
- In the app: header "Upload" opens a screen to pick up to 5 photos, type a name, pick a category and tick "my own photo / I have the right". Each phone can send 5 a day (15 a day per network).
- Every upload starts as **pending**: not in the public list, its images return 404 to everyone but the admin.
- Admin page, "Waiting for review": **Approve** puts it in everyone's app with "by <name>"; **Remove** deletes the images and the uploader sees "Not added".
- Live ones can be hidden, shown again or removed any time. Users can **Report** a photo from the viewer; 3 reports from different phones send it back to review.
- The uploader's "My uploads" list shows Being checked / In the app / Not added, and the morning notification tells them when one gets approved.

## Upload (admin, goes live at once)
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
5. For an existing database run `migrate-2.sql` once (adds status, uploader and reports).
6. Put the workers.dev URL in `app/.../Remote.kt` (`API`) and push: the next build talks to it.
