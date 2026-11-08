# Show of Hands: a voting system built with microservices

Users sign in with an email and password, then vote once in each question. An admin panel shows the vote counts and percentages, and lets the site owner add, edit and delete questions.

**Testing, Docker, GitHub Actions and deploying to Vercel and Render are in [TESTING_AND_DEPLOYMENT.md](TESTING_AND_DEPLOYMENT.md).**

| Folder | What it is | Port | Database |
|---|---|---|---|
| `auth-service` | Signs users in and issues tokens | 8081 | `auth_db` |
| `voting-service` | Polls, votes and results | 8082 | `voting_db` |
| `voting-client` | React website | 5173 | none |

## How the services work together

```
                 1. email + password
  React client ------------------------> auth-service ----> auth_db
  (browser)    <------------------------  (port 8081)       (users)
       |              2. signed token
       |
       |  3. every request carries the token
       v
  voting-service ----> voting_db
   (port 8082)         (poll, poll_option, vote)
```

- **Each service has its own database.** Neither service reads the other's tables.
- **The services never call each other.** `auth-service` signs a token using `JWT_SECRET`. `voting-service` uses the same secret to check that token, then takes the voter's email from it.
- **A user can't vote as someone else,** because the email comes from the signed token and not from anything the browser sends with the vote.

## Backend layers

A request always moves in this order:

```
Controller  ->  Service  ->  Repo  ->  Model / database table
```

| Layer | Its job | Example |
|---|---|---|
| Controller | Receives the HTTP request and returns the response | `PollController` |
| Service | Applies the rules | `PollService` checks for an earlier vote |
| Repo | Reads and writes the database | `VoteRepo` |
| Model | Describes one table row | `Vote` |

The `dto` folders hold the JSON sent and received, so database classes are never exposed directly.

### Sign-in: `POST /api/auth/signin`

```
AuthController.signIn()          receives the email and password, and validates them
  -> AuthService.signIn()        makes the email lowercase, then looks it up
       -> UserRepo.findByEmail() reads the users table
       -> User                   the row, with a BCrypt password hash
     Email is new:     saves a new User (first sign-in creates the account)
     Email exists:     password must match, otherwise 401
  -> JwtService.createToken()    creates the signed token, valid for 2 hours
```

### Listing polls: `GET /api/polls`

```
AuthInterceptor                  checks the token first, otherwise 401
  -> PollController.listPolls()
  -> PollService.listPolls()     hides vote counts for polls this email hasn't voted in
       -> PollRepo               polls and their options
       -> VoteRepo               vote counts and this email's votes
```

### Voting: `POST /api/polls/{pollId}/votes`

```
AuthInterceptor                  checks the token and takes the email from it
  -> PollController.castVote()
  -> PollService.castVote()
       -> PollRepo               poll must exist, otherwise 404
       -> PollOptionRepo         option must belong to this poll, otherwise 400
       -> VoteRepo               this email must not have voted here, otherwise 409
       -> VoteRepo.saveAndFlush  saves the Vote and returns the results
```

The `vote` table also has a unique rule on `poll_id` + `voter_email`. Even if two requests arrive at the same moment, PostgreSQL only accepts one.

## Set up PostgreSQL with pgAdmin

### 1. Check PostgreSQL is running

PostgreSQL runs as a Windows service, and usually starts with your laptop.

1. Press `Win + R`, type `services.msc`, and press Enter.
2. Find `postgresql-x64-15`.
3. If the status isn't **Running**, right-click it and choose **Start**.

### 2. Connect in pgAdmin

1. Open pgAdmin.
2. In the left panel, expand **Servers**, then click your PostgreSQL 15 server.
3. Enter the password you chose when you installed PostgreSQL.

The default username is `postgres`. To confirm yours, right-click the server, choose **Properties**, and open the **Connection** tab. The username is shown there, and the port should be `5432`.

### 3. Create the two databases

1. Under your server, right-click **Databases**, then choose **Create > Database...**.
2. In **Database**, type `auth_db`, then click **Save**.
3. Do the same again for `voting_db`.

Use those exact names. You don't need to create any tables, because the services create them when they first start.

### 4. Add your username and password

In the `voting-application` folder, copy `.env.example` to `.env` if you don't have a `.env` yet. Then change these two lines:

```
DB_USERNAME=postgres
DB_PASSWORD=your_pgadmin_password
```

If you copied `.env.example`, also change `JWT_SECRET` to your own random text of at least 32 characters. Both services read this one file. Git ignores it, so your password won't be committed.

### How the services read `.env`

Keep `.env` in the `voting-application` folder. Don't move it into `src/main/resources`, because everything in that folder gets packaged into the built jar, including your password.

Each service's `application.properties` loads the file with this line, which looks in the folder the service runs from and then the folder above it:

```properties
spring.config.import=optional:file:.env[.properties],optional:file:../.env[.properties]
```

The values are then used by name, such as `spring.datasource.password=${DB_PASSWORD}`. To add a new setting, add it to `.env`, use it in `application.properties`, and add it with a placeholder value to `.env.example`.

## Run the project

You need three terminals, all starting in the `voting-application` folder. Start them in this order.

**Terminal 1: auth-service**

```powershell
cd auth-service
.\mvnw.cmd spring-boot:run
```

**Terminal 2: voting-service**

```powershell
cd voting-service
.\mvnw.cmd spring-boot:run
```

**Terminal 3: React client**

```powershell
cd voting-client
npm install
npm run dev
```

Then open <http://localhost:5173>.

`npm install` is only needed the first time.

**Restart a service after changing its Java code.** A service keeps running the code it started with, even after a rebuild. The React client updates by itself while `npm run dev` is running.

### Run the services in IntelliJ IDEA

1. Open the `voting-application` folder as the project.
2. If a service isn't recognised, right-click its `pom.xml` and choose **Add as Maven Project**.
3. Open `AuthServiceApplication` or `VotingServiceApplication` and click the green **Run** arrow.

If you see `Could not resolve placeholder 'DB_USERNAME'`, open **Run > Edit Configurations** and set **Working directory** to that service's own folder.

### See your data in pgAdmin

After signing in and voting, right-click **Tables** and choose **Refresh**. The tables are under:

- **auth_db > Schemas > public > Tables** for `users`
- **voting_db > Schemas > public > Tables** for `poll`, `poll_option` and `vote`

To view rows, right-click a table and choose **View/Edit Data > All Rows**.

To see the results as a table, select `voting_db`, open **Tools > Query Tool**, and run:

```sql
SELECT p.question, o.label, COUNT(v.id) AS votes
FROM poll p
JOIN poll_option o ON o.poll_id = p.id
LEFT JOIN vote v ON v.option_id = o.id
GROUP BY p.id, p.question, o.id, o.label
ORDER BY p.id, votes DESC;
```

## Common problems

| What you see | Cause | Fix |
|---|---|---|
| `PKIX path building failed` when Maven runs | Avast scans HTTPS traffic, and Java doesn't trust Avast's certificate | Run the line below in that terminal, then try again |
| `password authentication failed` | Wrong login in `.env` | Use the same login as pgAdmin |
| `database "auth_db" does not exist` | Database wasn't created, or its name differs | Repeat step 3 |
| `Connection to localhost:5432 refused` | PostgreSQL isn't running | Repeat step 1 |
| `Could not resolve placeholder 'DB_USERNAME'` | The service can't find `.env` | Run it from its own folder, as shown above |
| `Can't reach the server` on the website | A service isn't running | Check terminals 1 and 2 |
| `Port 8081 was already in use` | That service is already running | Close the other copy |
| `No static resource api/admin/stats` | `auth-service` is still running code from before the admin panel | Restart it |
| Admin login says `Wrong password for this email.` | An old `auth-service` is running, and it treats the admin email as a normal account | Restart it, then use the password in the Admin panel section |
| A table seems empty in pgAdmin | The left panel hasn't refreshed, or you're in the wrong database | Right-click **Tables** and choose **Refresh**. Users are in `auth_db` and votes are in `voting_db` |

The Avast fix makes Java use the Windows certificate list and keeps certificate checks on:

```powershell
$env:MAVEN_OPTS="-Djavax.net.ssl.trustStoreType=Windows-ROOT"
```

## Admin panel

Sign in on the normal sign-in page with the demo admin login, and you're taken to `/admin`:

| Email | Password |
|---|---|
| `admin@gmail.com` | `admin123` |

The panel shows the number of registered users, how many people voted, turnout, total votes, and the votes and percentage for each option in every question.

- **The login is public.** It's hard-coded in `AuthService.java` and shown on the sign-in page, so anyone can open the panel and see the counts.
- **The panel shows totals only.** It never shows who voted for what, and the admin account can't vote.
- **It bypasses the "vote first" rule.** Anyone using the admin login can see results before voting.
- **Users and votes come from different services.** The browser asks `GET /api/admin/stats` on both `auth-service` and `voting-service`, because each service only reads its own database.

### Add, edit and delete questions

The **Add question**, **Edit** and **Delete** buttons ask for the **super password** first. The default is `tharshihan`. The public admin login alone can't change anything.

- **Add:** a question, an optional note shown under it, and 2 to 10 options.
- **Edit:** change the wording, add options, reorder them, or remove options.
- **Delete:** removes the question, its options and all its votes. The dialog says how many votes will be lost. This can't be undone.

Rules that protect the results:

- **An option with votes can be renamed but not removed.** Removing it would quietly delete people's votes. To remove those votes, delete the whole question.
- **Renaming an option keeps its votes.** Use renaming to fix typos, not to swap in a different answer, or the old votes will count for the new one.
- **The 4 sample questions are only added once,** the first time `voting-service` starts on an empty database. Deleting every question won't bring them back.

How the super password is checked:

- `voting-service` checks it on **every** change, not just when the dialog opens, so the browser can't skip it.
- Changes need **both** the admin login and the super password.
- After **5 wrong tries** in a row, all tries are refused for **10 minutes**, even with the right password. This stops guessing, but it also means someone typing wrong passwords on purpose can block you for 10 minutes.
- The browser keeps the password only while the dialog is open. It's never saved.
- It's set in `voting-service/src/main/resources/application.properties` as `app.admin.super-password=${SUPER_PASSWORD:tharshihan}`. Set `SUPER_PASSWORD` in `.env` or on your host to change it without editing code.

## What to know before deploying

### Decide these first

- **Anyone can open the admin panel.** The admin login is public, so everyone who visits the site can see the counts. To make the panel private, change the password in `AuthService.java` and remove the login from `SignIn.jsx`. It's still in the code, so anyone who can read the repo can see it.
- **The admin login reveals results before voting.** The app normally hides results until someone has voted, so early results can't sway them. Anyone using the admin login skips that rule.
- **Change the super password before you deploy.** The default, `tharshihan`, is written in `application.properties`. If your repository is public, anyone can read it there and change your questions. Set your own `SUPER_PASSWORD` on the host. Use a long password that isn't a name or a word, because anyone can open the admin panel and try passwords.
- **Votes can't be fully trusted yet.** Emails aren't verified, so one person can vote several times using made-up addresses. See [Known limits](#known-limits).

### Settings to change

Set these on your host. The `.env` file is ignored by Git, so it won't be deployed with your code.

| Setting | Used by | What to set |
|---|---|---|
| `DB_HOST`, `DB_PORT` | Both services | Your database server. These default to `localhost` and `5432`. |
| `DB_USERNAME`, `DB_PASSWORD` | Both services | Your database login. Don't reuse your local password. |
| `JWT_SECRET` | Both services | A new random secret of at least 32 characters. It must be the same in both services. Don't reuse your local one. |
| `APP_CORS_ALLOWED_ORIGIN` | Both services | Your website's address, such as `https://vote.example.com`. Other addresses are blocked. |
| `SUPER_PASSWORD` | `voting-service` | The password needed to add, edit or delete questions. Don't leave it as the default. |
| `VITE_AUTH_URL` | React client | The public address of `auth-service`. |
| `VITE_VOTING_URL` | React client | The public address of `voting-service`. |

Set the two `VITE_` values **before** running `npm run build`, because they're built into the website's files. Changing them later needs a new build. If they're missing, the live site will try to call `localhost`.

### Before you go live

1. Create the `auth_db` and `voting_db` databases on your database server.
2. Use HTTPS for the website and both services. Without it, passwords and tokens travel unencrypted.
3. Set your host to send unknown URLs to `index.html`. Otherwise, refreshing `/admin` or `/polls/1` gives a 404.
4. Limit sign-in attempts, which the app doesn't do yet. Without a limit, people can keep guessing passwords and creating accounts.
5. Plan database backups. Votes and users exist only in PostgreSQL.
6. Check that `ddl-auto=update` is safe for your changes, because it can't handle every change, such as renaming a column. Back up the database before deploying changes to the models.

After deploying, sign in as a test user and cast a vote, then check that the count appears in the admin panel. Test votes can't be removed from the website, so delete them from the `vote` table afterwards.

## Run the tests

```powershell
# Backend: from auth-service or voting-service
.\mvnw.cmd test

# Frontend: from voting-client
npm test
```

The backend tests use a temporary in-memory database, so they don't need PostgreSQL and don't touch your data. The frontend tests don't call the services. [TESTING_AND_DEPLOYMENT.md](TESTING_AND_DEPLOYMENT.md#run-the-tests) lists what each test covers.

## Known limits

- **Emails aren't verified.** Someone can sign in with an address they don't own, or vote again with a different address. Stopping that needs Google sign-in or emailed codes.
- **A mistyped email creates a new account,** because there's no signup step to catch it.
- **There's no password reset.** To reset a user, delete their row from `users` in pgAdmin. Their votes stay, and the next sign-in with that email sets a new password.
- **Sign-in attempts aren't rate limited.** Add a limit before putting this on the public internet.
- **The admin login is public and hard-coded.** See [What to know before deploying](#what-to-know-before-deploying).
- **The super password lockout is shared by everyone.** It doesn't tell people apart, so repeated wrong tries block the real owner too, for 10 minutes.
- **Deleted questions can't be restored.** Back up the database if you might need them.
- **The app is set up for local use by default.** The same section lists what to change for a real deployment.

To change the questions, use the [admin panel](#add-edit-and-delete-questions). The sample questions in `PollSeeder.java` are only added once, to an empty database.

## Ideas for improvement

None of these are built yet. Each section is in rough priority order, and effort is a rough guide: small is under a day, medium is a few days, and large is a week or more.

### Start here

These three give the most value for the effort:

1. **Google sign-in:** make "one email, one vote" trustworthy.
2. **Closing dates:** give each question a clear end and final result.
3. **Tests on real PostgreSQL:** catch database problems the in-memory tests can't.

### Make the votes trustworthy

| Idea | Why it helps | Effort |
|---|---|---|
| Google sign-in or emailed one-time codes | Proves the user owns the email. It also removes the need for passwords and password resets. | Medium |
| Limit sign-in attempts | Slows down password guessing and mass account creation. Bucket4j is one option. | Small |
| Sign tokens with a private and public key pair (RS256) | Today, anything holding `JWT_SECRET` can create tokens. With a key pair, `voting-service` can only check them, so a leak there can't be used to forge a voter. | Medium |
| Keep voters' choices private | The `vote` table stores each email beside its choice, so anyone with database access can see how a person voted. Storing who voted separately from the counts prevents this, but then a voter's own choice can't be shown back to them unless it's stored on their side. | Medium |
| Move the token out of `localStorage` | An `HttpOnly` cookie can't be read by JavaScript, which limits the damage from a script injection attack. It needs CSRF protection too. | Medium |

### Features for users

| Idea | Why it helps | Effort |
|---|---|---|
| Closing dates | Gives each question a clear end and final result. | Small |
| Private admin accounts | A real admin login per person would replace the public login and the shared super password, and show who changed what. | Medium |
| Shuffle the option order | Python is always listed first in its poll, and first place can attract extra votes. Shuffling for each voter reduces this. | Small |
| Live results | Update the bars as votes arrive, using Server-Sent Events. | Medium |
| Public results page | Let people see final results for closed polls and share a link without signing in. | Small |
| Change a vote until the poll closes | Votes are final today. This would forgive mistaken clicks. | Small |
| Results over time | Show a chart of how opinion changed. The `cast_at` column already stores the time of each vote. | Medium |

### Make it easier to run and maintain

| Idea | Why it helps | Effort |
|---|---|---|
| Tests on real PostgreSQL with Testcontainers | The automated tests use H2, which doesn't behave exactly like PostgreSQL. | Small |
| Browser tests with Playwright | Tests the full flow in a real browser, including what the unit tests can't, such as the dialog hiding the page behind it. | Medium |
| Database migrations with Flyway | `ddl-auto=update` can't safely handle every change, such as renaming a column. Flyway keeps each change as a versioned script. | Medium |
| Health checks with Spring Boot Actuator | Shows whether each service and its database are working. | Small |
| API documentation with springdoc-openapi | Generates a page listing every endpoint, which is also useful for testing. | Small |
| Browser tests in the repo with Playwright | Catches problems in the full flow. A browser test is what found the bug that hid results after voting. | Medium |

### Prepare for more traffic

| Idea | Why it helps | Effort |
|---|---|---|
| Add an index on `vote.voter_email` | The existing unique index starts with `poll_id`, so finding one person's votes gets slower as the table grows. | Small |
| Count votes for one poll at a time | `castVote` currently counts votes for every poll, even though it only returns one. | Small |
| Cache vote counts for a few seconds | Popular polls wouldn't need to recount every vote on each page load. | Medium |
| API gateway | Gives the client one address, and one place for rate limits and HTTPS. It becomes more useful as services are added. | Medium |

### What can wait

- **Eureka:** service discovery helps when many services move between addresses. Two services on fixed ports don't need it.
- **Kafka or RabbitMQ:** these are worth adding when other services need to react to votes, such as sending notifications or building analytics. For now, they'd add more to run than they'd give back.
- **Splitting more services:** a separate results service only pays off once results have different scaling needs from voting.
