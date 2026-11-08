# Testing and deployment

How to test Show of Hands, run it with Docker, check every push with GitHub Actions, and put it online with Vercel and Render.

For setting up PostgreSQL, the admin panel and day-to-day running, see the main [README](README.md).

**Contents**

1. [Do you need Docker and GitHub Actions?](#do-you-need-docker-and-github-actions)
2. [Run the tests](#run-the-tests)
3. [Run everything with Docker](#run-everything-with-docker)
4. [Check every push with GitHub Actions](#check-every-push-with-github-actions)
5. [Deploy](#deploy)
6. [Deploy problems](#deploy-problems)

## Do you need Docker and GitHub Actions?

| Tool | Vercel (frontend) | Render (backend) | What it gives you |
|---|---|---|---|
| **Docker** | Not needed. Vercel builds the React app itself. | **Needed.** Render has no built-in Java support, so it builds each service from its `Dockerfile`. | You also get the whole app running locally with one command. |
| **GitHub Actions** | Not needed. Vercel deploys on every push by itself. | Not needed. Render deploys on every push by itself. | Runs all tests on every push, so broken code is caught before it goes live. |

So the minimum is: **Dockerfiles for Render**, and nothing else. This repo uses GitHub Actions too, and tells Render to deploy only after the tests pass. That's the setup this guide describes.

### Files added for this

| File | Used by | What it does |
|---|---|---|
| `auth-service/Dockerfile`, `voting-service/Dockerfile` | Render, Docker Compose, CI | Builds each service into a container |
| `voting-client/Dockerfile`, `voting-client/nginx.conf` | Docker Compose, CI | Builds the website and serves it with nginx. Vercel doesn't use these. |
| `docker-compose.yml`, `docker/postgres/init-databases.sql` | Docker Compose | Runs PostgreSQL, both services and the website together |
| `.github/workflows/ci.yml` | GitHub Actions | Runs all tests and builds the Docker images |
| `.github/workflows/cd.yml` | GitHub Actions | Optional. Deploys after tests pass. Does nothing until you add secrets. |
| `render.yaml` | Render | Creates both services on Render in one go |
| `voting-client/vercel.json` | Vercel | Build settings, and sends `/admin` and `/polls/1` to the React app |
| `.gitattributes` | Git | Keeps `mvnw` in Linux line endings, which Docker and GitHub Actions need |

## Run the tests

### Backend tests

Run these from each service's folder:

```powershell
cd auth-service
.\mvnw.cmd test

cd ..\voting-service
.\mvnw.cmd test
```

On macOS or Linux, use `./mvnw test` instead.

The tests use a temporary in-memory H2 database, so they don't need PostgreSQL and never touch your data. You don't need to stop the running services either.

| Service | Test file | What it covers |
|---|---|---|
| `auth-service` | `AuthFlowTest` | Sign-in and account creation, wrong passwords, password rules, tokens, the admin login, the user count, CORS |
| `voting-service` | `VotingFlowTest` | Voting once per question, hidden results before voting, tokens, admin totals, the admin account can't vote |
| `voting-service` | `AdminPollTest` | Adding, editing and deleting questions, the super password and its 10-minute lockout, protecting voted options |

Useful commands:

```powershell
# Run one test class
.\mvnw.cmd test -Dtest=AdminPollTest

# Run one test method
.\mvnw.cmd test -Dtest=AdminPollTest#anOptionWithVotesCannotBeRemoved
```

If a test fails, its full output is in `target/surefire-reports`.

If Maven fails with `PKIX path building failed`, run this in the same terminal first:

```powershell
$env:MAVEN_OPTS="-Djavax.net.ssl.trustStoreType=Windows-ROOT"
```

### Frontend tests

The React tests use [Vitest](https://vitest.dev) and [React Testing Library](https://testing-library.com/docs/react-testing-library/intro/). They don't call the real services: each test replaces the API calls with fake ones.

```powershell
cd voting-client
npm install        # first time only
npm test           # run all tests once
npm run test:watch # rerun tests when you save a file
```

| Test file | What it covers |
|---|---|
| `src/api.test.js` | Requests sent to each service, error messages, the super password header |
| `src/pages/SignIn.test.jsx` | Signing in, showing errors, the demo admin login |
| `src/pages/Admin.test.jsx` | Totals and percentages, the super password before adding, protecting voted options, deleting |

To add a test, create a file ending in `.test.jsx` next to the component. The setup is in `vite.config.js` and `src/test/setup.js`.

### Check it by hand

Automated tests don't cover everything a person sees. Before a release, try this in the browser:

1. Sign in as a new user, vote in every question, and check the results appear.
2. Sign out, sign in as the admin, and check the counts went up.
3. Add a question with the super password, then check a voter can see it.
4. Edit it, then delete it.
5. Try the site at phone width.

## Run everything with Docker

Docker Compose starts PostgreSQL, both services and the website together. You don't need Java, Node or pgAdmin set up for this, only [Docker Desktop](https://www.docker.com/products/docker-desktop/).

**Before you start:** stop any services you're running with `mvnw` or IntelliJ, because Docker uses the same ports 8081 and 8082. Your normal PostgreSQL can keep running: Docker uses its own database, so your pgAdmin data isn't used or changed.

Docker reads `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET` and optionally `SUPER_PASSWORD` from the `.env` file in the `voting-application` folder.

```powershell
# From the voting-application folder

# Build and start everything, then open http://localhost:8080
docker compose up --build

# Same, but in the background
docker compose up --build -d

# See what's running
docker compose ps

# Follow one service's logs
docker compose logs -f voting-service

# Rebuild one service after changing its code
docker compose up --build -d voting-service

# Stop everything. The database is kept.
docker compose down

# Stop everything and delete the database, for a fresh start
docker compose down -v
```

The first build takes a few minutes, because it downloads Java, Node and every dependency. Later builds are faster.

### If the build fails with "certificate is not trusted"

If you see `The certificate of 'repo.maven.apache.org' is not trusted` or `Failed to fetch ... apache-maven`, Avast is scanning HTTPS traffic. Windows trusts Avast's certificate, but containers don't, so downloads inside Docker fail. This only happens on your computer: GitHub Actions and Render don't run Avast.

To fix it, turn off Avast's HTTPS scanning while you build:

1. Open Avast and go to **Menu > Settings > Protection > Core Shields**.
2. Under **Web Shield**, untick **Enable HTTPS scanning**.
3. Run `docker compose up --build` again.
4. Tick the box again when the build has finished. Later starts with `docker compose up`, without `--build`, don't download anything.

The menu names can differ slightly between Avast versions.

| Address | What it is |
|---|---|
| <http://localhost:8080> | The website |
| <http://localhost:8081> | `auth-service` |
| <http://localhost:8082> | `voting-service` |

To build and run one image on its own:

```powershell
docker build -t voting-service ./voting-service
docker run --rm -p 8082:8082 `
  -e SPRING_DATASOURCE_URL="jdbc:postgresql://host.docker.internal:5432/voting_db" `
  -e DB_USERNAME=postgres -e DB_PASSWORD=your_password `
  -e JWT_SECRET=your_secret_of_at_least_32_characters `
  voting-service
```

`host.docker.internal` is how a container reaches the PostgreSQL running on your computer.

## Check every push with GitHub Actions

`.github/workflows/ci.yml` runs on every push to `main` and on every pull request. It has four jobs:

| Job | What it does |
|---|---|
| Test auth-service | `./mvnw test` |
| Test voting-service | `./mvnw test` |
| Test and build voting-client | `npm ci`, `npm test`, `npm run build` |
| Build Docker images | Builds all three images, after the tests pass, so a broken `Dockerfile` is caught before Render tries it |

There's nothing to set up: push the `.github` folder and it runs. See the results in the **Actions** tab on GitHub, or as a tick or cross next to each commit.

**Commit `voting-client/package-lock.json`.** CI runs `npm ci`, which needs this file to install exactly the same packages each time. It used to be ignored by Git, and that's now fixed.

### Block merges that fail the tests

To stop anyone merging a pull request with failing tests:

1. On GitHub, open **Settings > Branches** and add a rule for `main`.
2. Turn on **Require status checks to pass**.
3. Choose the four CI jobs.

## Deploy

```
  Browser
     |
     |  website files
     +-------------------------> Vercel: voting-client
     |
     |  API calls with the token
     +-------------------------> Render: auth-service ----+
     +-------------------------> Render: voting-service --+--> PostgreSQL: auth_db, voting_db
```

You'll set up the database first, then the services, then the website, and finally connect them.

### Step 1: Create the databases

The app needs two PostgreSQL databases, `auth_db` and `voting_db`.

**Recommended: Neon (free, doesn't expire)**

[Render's free database](https://render.com/docs/free) is deleted 30 days after you create it, unless you upgrade it, and you can only have one. [Neon](https://neon.com)'s free plan doesn't expire.

1. Sign up at [neon.com](https://neon.com) and create a project. Pick the region closest to your Render region.
2. Open **Databases** and create `auth_db` and `voting_db`.
3. Click **Connect**, turn **off** connection pooling, and copy the details. You need the host, the user and the password.
4. Write down two JDBC addresses, one per database:

```
jdbc:postgresql://<host>/auth_db?sslmode=require
jdbc:postgresql://<host>/voting_db?sslmode=require
```

The `<host>` looks like `ep-cool-name-123456.eu-central-1.aws.neon.tech`.

**Alternative: Render Postgres**

Use this if you'll pay for it, or only need the site for under 30 days.

1. On Render, choose **New > Postgres** and create it in the same region as your services.
2. Render creates one database with a generated name. Connect with the **External Database URL** from pgAdmin or `psql`, and run `CREATE DATABASE auth_db;` and `CREATE DATABASE voting_db;`.
3. Use the **Internal** hostname in the JDBC addresses, such as `jdbc:postgresql://dpg-xxxx-a/voting_db`. It's faster and needs no `sslmode`.

Render shows addresses starting with `postgresql://user:password@host/db`. Spring needs the JDBC form above, with the user and password set separately.

### Step 2: Deploy the services on Render

1. Push this repo to GitHub, including `render.yaml` and the `Dockerfile`s.
2. On [Render](https://render.com), choose **New > Blueprint** and pick the repo.
3. Render reads `render.yaml` and shows two services: `voting-auth-service` and `voting-voting-service`. It asks for these values:

| Value | `voting-auth-service` | `voting-voting-service` |
|---|---|---|
| `SPRING_DATASOURCE_URL` | JDBC address for `auth_db` | JDBC address for `voting_db` |
| `DB_USERNAME`, `DB_PASSWORD` | Your database user and password | Same |
| `APP_CORS_ALLOWED_ORIGIN` | Enter `https://example.com` for now. You'll fix it in step 4. | Same |
| `SUPER_PASSWORD` | Not used | A new, long password. Not `tharshihan`. |

`JWT_SECRET` is created for you as a random value, shared by both services.

4. Click **Apply**. The first build takes about 5 to 10 minutes.
5. When both are **Live**, copy their addresses, such as `https://voting-auth-service.onrender.com`.

To check a service is running, open `<address>/api/admin/stats` in your browser. `{"message":"Please sign in again."}` means it's working.

**Without the Blueprint:** choose **New > Web Service**, pick the repo, and set **Language** to **Docker**, **Root Directory** to `auth-service`, and **Instance Type** to **Free**. Add the environment variables from the table, plus `JWT_SECRET`, using the same value in both services. Repeat for `voting-service`.

### Step 3: Deploy the website on Vercel

1. On [Vercel](https://vercel.com), choose **Add New > Project** and import the repo.
2. Set **Root Directory** to `voting-client`. Vercel then detects Vite and uses `vercel.json`.
3. Under **Environment Variables**, add:

| Name | Value |
|---|---|
| `VITE_AUTH_URL` | Your `auth-service` address from step 2, with no `/` at the end |
| `VITE_VOTING_URL` | Your `voting-service` address from step 2, with no `/` at the end |

4. Click **Deploy**. When it's done, copy your site's address, such as `https://voting-client.vercel.app`.

These values are built into the website's files. If you change them later, redeploy on Vercel for the change to apply.

### Step 4: Connect the website to the services

The services block requests from any website except the one in `APP_CORS_ALLOWED_ORIGIN`.

1. On Render, open each service's **Environment** page.
2. Set `APP_CORS_ALLOWED_ORIGIN` to your Vercel address, such as `https://voting-client.vercel.app`, with no `/` at the end.
3. Save. Render restarts the service.

Only that one address is allowed. Vercel's preview deployments have different addresses, so they can load but can't sign in.

### Step 5: Test the live site

1. Open your Vercel address. The first load can take up to a minute, because free Render services sleep when unused.
2. Sign in as a new user and vote.
3. Sign in as the admin and check the vote appears.
4. Test adding a question with your new super password, then delete it.

### How deploys work after setup

There are two ways to deploy new code. Pick one.

**Option A: let Render and Vercel deploy (recommended)**

This is what `render.yaml` sets up, and needs nothing else.

1. You push to `main`.
2. GitHub Actions runs the tests.
3. Render deploys the services **only if all checks pass**, because of `autoDeployTrigger: checksPass`.
4. Vercel deploys the website straight away, without waiting for the tests.

If you set up a service without the Blueprint, set **Settings > Auto-Deploy** to **After CI Checks Pass** on Render.

**Option B: let GitHub Actions deploy everything**

Use this if you want the website to wait for the tests too. `.github/workflows/cd.yml` runs after CI passes on `main`.

1. Turn off auto-deploy on both services: on Render, set **Settings > Auto-Deploy** to **Off**.
2. On Render, copy each service's **Settings > Deploy Hook** address.
3. Turn off Vercel's own deploys. In `voting-client/vercel.json`, add `"git": { "deploymentEnabled": false }`.
4. Link the Vercel project on your computer to get its IDs:

```powershell
cd voting-client
npx vercel link
# The IDs are now in voting-client/.vercel/project.json
```

5. On Vercel, create a token under **Account Settings > Tokens**.
6. On GitHub, add these under **Settings > Secrets and variables > Actions**:

| Secret | Where to find it |
|---|---|
| `RENDER_AUTH_DEPLOY_HOOK` | `auth-service` deploy hook from step 2 |
| `RENDER_VOTING_DEPLOY_HOOK` | `voting-service` deploy hook from step 2 |
| `VERCEL_TOKEN` | The token from step 5 |
| `VERCEL_ORG_ID` | `orgId` in `.vercel/project.json` |
| `VERCEL_PROJECT_ID` | `projectId` in `.vercel/project.json` |

Don't commit the `.vercel` folder. Each deploy hook address works on its own as a password, so keep it secret.

### Free plan limits

- **Render services sleep after 15 minutes without visitors.** The next visit wakes them, which takes up to a minute. Each service wakes separately.
- **Render's free plan gives 750 hours a month** across all services. Sleeping services don't use hours.
- **Render's free services have 512 MB of memory.** The Dockerfiles limit Java to 75% of it.
- **Neon's free databases pause after 5 minutes without use** and wake on the next request, which adds a short delay.
- **Render's free database is deleted after 30 days** unless you upgrade it. Neon's isn't.

Check [Render's free plan page](https://render.com/docs/free) and [Neon's pricing](https://neon.com/pricing) before relying on these, because limits change.

## Deploy problems

| What you see | Cause | Fix |
|---|---|---|
| `Can't reach the server` on the live site | Wrong `VITE_` addresses, or the services are still waking up | Wait a minute and retry. Then check the `VITE_` values on Vercel and redeploy. |
| A CORS error in the browser console | `APP_CORS_ALLOWED_ORIGIN` doesn't exactly match your Vercel address | Copy the address from the browser bar, without a `/` at the end |
| The live site calls `localhost` | The `VITE_` values were missing when Vercel built the site | Add them on Vercel and redeploy |
| `404` when refreshing `/admin` | `vercel.json` isn't being used | Check the Vercel project's **Root Directory** is `voting-client` |
| Render logs show `Connection refused` or `Connection attempt failed` | Wrong database address | Use the JDBC form. Add `?sslmode=require` for Neon. |
| Render logs show `password authentication failed` | Wrong database user or password | Copy them again from Neon or Render |
| Render logs show `prepared statement "S_1" already exists` | Neon's connection pooling is on | Use the host without `-pooler` in its name |
| Signing in works, but voting says `Please sign in again.` | `JWT_SECRET` is different in the two services | Use the same value in both, or the shared group from `render.yaml` |
| A local Docker build says a certificate isn't trusted | Avast is scanning HTTPS | See [the Avast fix](#if-the-build-fails-with-certificate-is-not-trusted) |
| Render says the service ran out of memory | Java used more than 512 MB | Upgrade the instance, or lower `MaxRAMPercentage` in the `Dockerfile` |
| Render never deploys | A CI check failed, and `checksPass` is waiting for all of them | Fix the failing test in the **Actions** tab on GitHub |
| CI fails with `Permission denied` on `mvnw` | The script isn't marked as runnable | The workflow runs `chmod +x mvnw` first. Check that step is still there. |
