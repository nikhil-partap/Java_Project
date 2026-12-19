# Quick Deployment Guide (Render + Vercel)

This project has two parts:
- `backend/`: Plain Java 21 REST server (`com.campusmarketplace.Main`) backed by MySQL.
- `frontend/`: React + Vite SPA.

---

## 1. MySQL Database (Required for Backend)

Render does not include managed MySQL, so create a free MySQL database on any provider (e.g. **Aiven**, **TiDB Cloud**, **Railway**, or **Clever Cloud**), then run `backend/schema.sql` (skipping the `CREATE USER ... 'localhost'` lines if your cloud provider already gives you a user & database).

Keep your JDBC URL, username, and password ready:
```text
DB_URL=jdbc:mysql://<host>:<port>/<database>?useSSL=true&requireSSL=true
DB_USER=<user>
DB_PASSWORD=<password>
```

---

## 2. Deploy on Render (Backend, or Full Stack via Blueprint)

1. Push this repo to GitHub.
2. In the [Render Dashboard](https://dashboard.render.com/), click **New +** -> **Blueprint** and select this repository.
3. Render reads `render.yaml` and creates:
   - **`campus-marketplace-backend`** (Docker Web Service using `backend/Dockerfile`, health check `/api/health`)
   - **`campus-marketplace-frontend`** (Static Site, optional if you prefer Vercel)
4. Enter the environment variables when prompted:
   - `DB_URL`, `DB_USER`, `DB_PASSWORD` for the backend
   - `VITE_API_URL` (set to your Render backend URL, e.g. `https://campus-marketplace-backend.onrender.com`) if deploying the frontend on Render
   - Optional: set `CORS_ORIGIN` on the backend to your Vercel/Render frontend URL (defaults to `*`).

---

## 3. Deploy Frontend on Vercel

1. In the [Vercel Dashboard](https://vercel.com/new), import this repository.
   - Works both if you leave **Root Directory** as `.` (uses root `vercel.json`) or set it to `frontend` (uses `frontend/vercel.json`).
2. Add the environment variable:
   - `VITE_API_URL` = `https://<your-render-backend>.onrender.com`
3. Click **Deploy**.
