# BuyBeacon portal

One web app with two sections:

- `/firma`: the company admin manages the stores, their product lists and the
  store managers; a manager handles only the products of their stores. Many
  stores can be added from a CSV file
  (`magazin;adresa;cod postal;responsabil;email;telefon`, the first three are
  required): the portal adds them one by one and must stay open until it ends.
  On the products page of a store, the company admin can create a key with which
  a program uploads the list; the key is shown only once.
- `/admin`: an admin manages companies, can disable a store and settles disputed
  product categories.

`/firma/parola#...` is the page of the emailed link where people choose their
password.

Both use the backend API and have separate logins. The token is kept in
`sessionStorage`, so closing the tab ends the session.

## Run it locally

Needs Node 24.15 or newer and a running backend.

```
npm ci
npm run dev
```

`/api` is forwarded to `http://127.0.0.1:8080`. Set `API_URL` for another
address.

## Checks

```
npm run lint
npm test
npm run build
```

## Deployment

The image serves the built files with nginx and forwards `/api` to the
`backend` container, so the browser uses a single address. It is the `portal`
service in `backend/docker-compose.yml`, on port 8092 of the host, and a push
to `main` that changes `portal/` rebuilds it.
