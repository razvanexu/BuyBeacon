# BuyBeacon

**Never walk past the shop that has what you need.**

BuyBeacon is a shopping list that knows where you are. Write down what you need
to buy (milk, a light bulb, cat food, a phone charger), and keep living your day.
When you pass near a shop that sells it, your phone tells you, even if the app
is closed and the phone is in your pocket.

- **Just a list.** Type the product. The first time you add something new, you
  tell the app what kind of shop sells it (supermarket, pharmacy, hardware store…);
  after that it already knows, for everyone.
- **Reminders on the go.** While you walk or drive, BuyBeacon watches for nearby
  shops that match your list and sends one notification for the closest one,
  instead of spamming you.
- **A live map.** See every matching shop around you. The icon on a pin is the
  category and the color is the distance: green for the closest or the one you
  chose, yellow within 500 m, red farther. Tap a pin to see which of your
  products it may have. The pins update as you move.
- **What is in stock.** Companies upload the products of their stores in the web
  portal, and the app shows which shop near you has yours in stock.
- **Small shops too.** Besides the big chains, it finds neighbourhood stores
  from OpenStreetMap that map apps often miss.

This monorepo has three parts:

| Folder      | What                                  | Stack                          |
|-------------|---------------------------------------|--------------------------------|
| `frontend/` | Mobile app ([README](frontend/README.md)) | Flutter / Dart, Provider, Tracelet |
| `backend/`  | Shop-discovery REST API               | Java 21, Spring Boot 4, PostgreSQL |
| `portal/`   | Web portal for companies and admins ([README](portal/README.md)) | React, TypeScript, Vite |

## How it works

1. The user adds a product. The first time a product name is seen, the app asks
   for its shop category (supermarket, pharmacy, hardware store, …). Picks are
   stored in a small shared product → category dictionary on the backend.
2. The app sends the product list plus its current location to
   `POST /api/shops/find`.
3. The backend groups the products by the types of shops that sell them and
   searches once per group:
   - **OpenStreetMap (Overpass)** is the main source. Results are saved per area
     in the database and reused for 7 days.
   - **Google Places API (New)** is called only when OpenStreetMap has fewer than
     5 matching shops within 1 km, up to a daily cap. If Overpass is unavailable,
     the same rule applies.
4. Results are deduplicated per physical branch (Google `place_id`, or name +
   ≤75 m across sources) and returned with each shop's `source`
   (`google_places` or `openstreetmap`) and `matchConfidence` (currently
   always `CATEGORY_MATCH`).
5. The app registers proximity checks around those shops, re-fetches after
   moving ≥300 m, and notifies the closest shop nearby for each product.

## API

| Method | Path                          | Purpose                                   |
|--------|-------------------------------|-------------------------------------------|
| POST   | `/api/shops/find`             | Find nearby shops for a list of products  |
| POST   | `/api/shops/stock`            | Read the stock uploaded by the shops      |
| GET    | `/api/products/category`      | Look up a product's known category        |
| POST   | `/api/products/category`      | Save the user's category pick             |
| GET    | `/api/products/categories`    | List pickable categories                  |
| GET    | `/api/limits`                 | The caller's product limit                |
| POST   | `/api/auth/register`          | Create an account and get a token         |
| POST   | `/api/auth/login`             | Log in and get a token                    |
| PUT    | `/api/me/password`            | Change the password, needs a token        |
| GET    | `/api/me/list`                | Get the account's list, needs a token     |
| POST   | `/api/me/list`                | Add a product to the account's list       |
| PUT    | `/api/me/list/{id}`           | Rename a product or mark it as bought     |
| DELETE | `/api/me/list/{id}`           | Remove a product from the account's list  |
| PUT    | `/api/me/list/{id}/target-shop` | Choose the only shop for a product      |
| DELETE | `/api/me/list/{id}/target-shop` | Accept any shop for the product again   |
| GET    | `/api/taxonomy/search?q=`     | Suggest exact categories for a product    |
| GET    | `/api/taxonomy/main-categories` | Main categories, if no suggestion fits  |
| GET    | `/api/admin/users`            | List the accounts, admins only            |
| PUT    | `/api/admin/users/{id}`       | Change a role, disable or enable, admins  |
| GET    | `/api/admin/companies`        | List the companies, admins only           |
| POST   | `/api/admin/companies`        | Create a company and its admin account, admins |
| PATCH  | `/api/admin/companies/{id}`   | Rename, disable or enable a company, set a new password, admins |
| PUT    | `/api/admin/companies/{id}/email` | Change the email of a company admin, admins |
| GET    | `/api/admin/companies/{id}/managers` | The store managers of a company, admins |
| POST   | `/api/admin/companies/{id}/password-link` | Email the password link again, admins |
| GET    | `/api/admin/stores?status=`   | Stores of all companies, admins           |
| PATCH  | `/api/admin/stores/{id}/status` | Disable or activate a store, admins     |
| POST   | `/api/company/auth/login`     | Log in as a company                       |
| POST   | `/api/company/auth/password-link` | Email a link for a new password       |
| POST   | `/api/company/auth/password`  | Choose a password with the emailed link   |
| GET    | `/api/company/me`             | The logged-in account and its company     |
| GET    | `/api/company/managers`       | The store managers of the company         |
| POST   | `/api/company/managers`       | Add a store manager, who gets a link by email |
| PATCH  | `/api/company/managers/{id}`  | Change, disable or enable a store manager |
| POST   | `/api/company/managers/{id}/password-link` | Email the password link again |
| GET    | `/api/company/stores`         | The company's stores                      |
| POST   | `/api/company/stores`         | Add a store, active right away            |
| PUT    | `/api/company/stores/{id}`    | Change a store                            |
| DELETE | `/api/company/stores/{id}`    | Delete a store, `?version=` required      |
| GET    | `/api/company/map/address`    | Find an address on the map                |
| GET    | `/api/company/map/store-place` | Find a store from its name and address, for the file import |
| GET    | `/api/company/map/address-check` | Compare an address with a place on the map |
| GET    | `/api/company/map/shops`      | OpenStreetMap shops around a place        |
| GET    | `/api/company/stores/{id}/products` | The products of a store, with stock |
| PUT    | `/api/company/stores/{id}/products` | Replace them with a CSV file        |
| GET    | `/api/company/stores/{id}/products/file` | Download them as a CSV file    |
| POST   | `/api/company/stores/{id}/products/copy` | Copy them from another store, without stock |
| POST   | `/api/company/stores/{id}/api-key` | Create the key for uploads from a program, shown once, `?replace=true` if it has one |
| DELETE | `/api/company/stores/{id}/api-key` | Stop the key                         |
| PUT    | `/api/store/products`         | Replace the products of the store that has the key |
| GET    | `/api/admin/product-categories/disputes` | Products voted in different categories, admins |
| PUT    | `/api/admin/product-categories/override` | Choose the category of a product, admins |
| DELETE | `/api/admin/product-categories/override?product=` | Let the votes decide again, admins |
| GET    | `/api/admin/product-categories/votes?product=` | The votes for a product, admins |
| DELETE | `/api/admin/product-categories/votes?product=&userId=` | Delete a vote, admins |
| GET    | `/api/admin/settings`         | Limits and shop search settings, admins   |
| PATCH  | `/api/admin/settings`         | Change some of the settings, admins       |
| GET    | `/api/admin/category-mappings` | Shops that sell each category, admins    |
| PUT    | `/api/admin/category-mappings/{id}` | Add or replace a mapping, admins    |
| DELETE | `/api/admin/category-mappings/{id}` | Delete a mapping, admins            |

Company accounts are separate from app accounts: a company token works only
under `/api/company`, and an app token never does. A company has one admin and
any number of store managers. A manager sees only their stores and handles only
the products of those stores; everything else needs the company admin.

Nobody chooses a password for somebody else: the company admin and the managers
get a link by email (3 days, one use). A forgotten password gets a new link for
one hour. With account emails off (`accountEmailsEnabled`), a company is created
with a password chosen by the general admin and managers cannot be added.

### Product list of a store

A CSV UTF-8 file, at most 2,000 products, columns separated by `;` or `,`:

```
nume;categorie;stoc
Lapte Zuzu 3,5% 1L;;12
Whiskas pui 1,4kg;Hrană pentru pisici;
```

- Only `nume` is required. `categorie` is a taxonomy id or an exact name; without it,
  the server chooses one from the product name.
- Every upload replaces the whole list. A file with only the column names empties it, but
  only with `?removeAll=true`. If a row is not valid, nothing is saved and the response
  lists the invalid rows.
- The upload needs `?locationVersion=` and `?productsUploadedAt=` (left out if it is null),
  as returned with the products. If the store moved or other products were saved meanwhile,
  the answer is 409. Copying from another store needs the same.
- If the store moves (address, coordinates or another map shop), its products are hidden
  until the next upload.
- `POST /api/shops/find` returns `availability` for the products found in such a list:
  `IN_STOCK`, `OLD_STOCK` or `SOLD_HERE` (no stock or stock 0). A stock of 1 to 5 turns
  into `SOLD_HERE` after 24 hours, a higher one into `OLD_STOCK` after 7 days. Both can be
  changed in the settings, and an admin can give a company its own number of days
  (`stockDays`). Only active stores of enabled companies are used.
- `POST /api/shops/stock` returns the same data without searching the map: the stores near
  the user and at most 10 of the chosen shops (`shopIds`), at any distance. Nothing is
  known about the stock of a shop missing from the answer.

### Uploads from a program

The company admin creates a key for a store. The key is shown once, only its SHA-256 hash
is stored. A store has one key: a new one replaces it only with `?replace=true`, otherwise
the answer is 409. The program sends the same CSV file:

```
curl -T produse.csv -H "Content-Type: text/csv" -H "X-Api-Key: bb_..." \
  https://buybeacon.cloudavenue.ro/api/store/products
```

- The store is found from the key, so no id or version is needed. The list replaces the
  current one, unless a newer one was saved while the file was being sent (409).
- A file without products is refused, so a failed export does not empty the store.
- Uploads stop while the store (409) or its company (403) is disabled.
- After 100 wrong keys in 15 minutes from one address, its uploads are refused (429) until
  the 15 minutes end.

Interactive docs are at `/swagger-ui.html` when running locally (disabled
under the `prod` profile).

## Running the backend

Create `backend/.env`. It isn't committed:

```
GOOGLE_MAPS_API_KEY=...
DB_PASSWORD=...
# optional
DB_USERNAME=buybeacon
JWT_SECRET=...               # required, at least 32 bytes
ADMIN_EMAIL=...              # optional, admin account created at startup
ADMIN_PASSWORD=...           # used only when that account is created
DEBUG_LOG_TOKEN=...          # enables the temporary /api/debug/log sink
OVERPASS_URL=...             # default: https://overpass-api.de/api/interpreter
OVERPASS_ENABLED=true
PORTAL_URL=...               # used in emailed links, default: https://buybeacon.cloudavenue.ro
```

**Docker (backend + PostgreSQL + Overpass):**

```
cd backend
docker compose up -d --build
```

The API is exposed on host port `8090` and runs with `SPRING_PROFILES_ACTIVE=prod`.
After a base-image or dependency change, rebuild with
`docker compose build --no-cache backend`.

**Locally (no Docker for the app itself):** start `postgres` (and optionally
`overpass`) from the compose file, then:

```
cd backend
./mvnw spring-boot:run
./mvnw test
./mvnw verify    # tests, plus at least 70% line coverage
```

`test` and `verify` write the coverage report to
`backend/target/site/jacoco/index.html`. In CI, the percentages are in the
summary of the run and the report is the artifact `backend-coverage`.

## Running the app

See [`frontend/README.md`](frontend/README.md). In short:
`flutter pub get`, then `flutter run` (LAN backend), or build a release APK
pointing at the public backend with
`--dart-define=API_BASE_URL=https://buybeacon.cloudavenue.ro`.

## Deployment

The backend and the portal run on a home server and are exposed through a
Cloudflare Tunnel at `https://buybeacon.cloudavenue.ro` (`/api`, `/firma`,
`/admin`). GitHub Actions deploys every backend or portal change that reaches
`main`. Apps older than 0.6.0 still use `https://api.cloudavenue.ro`.

## Known limitations

- The public Overpass server is rate-limited and often returns
  `502 at capacity`, so `docker-compose.yml` runs its own, with the map of
  Romania. If it stops, saved results are used where there are any.
- Results are only as good as Google's and OSM's categorization: a business
  mis-tagged as a supermarket on Google will show up as one.
- `DebugLogController` / `DebugFileLogger` are temporary diagnostics tooling
  and will be removed.

Map data from OpenStreetMap is © OpenStreetMap contributors, available under
the [ODbL](https://www.openstreetmap.org/copyright).

The notification icons are from
[Material Symbols](https://github.com/google/material-design-icons), under the
Apache License 2.0.
