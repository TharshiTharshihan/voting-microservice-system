# Show of Hands: a voting system built with microservices

Users sign in with an email and password, then vote once in each of four polls.

The older quiz code (`client`, `quizApp`, `question-service`) is separate and isn't used by this system.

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

Open the `.env` file in the `Quiz-Application` folder and change these two lines:

```
DB_USERNAME=postgres
DB_PASSWORD=your_pgadmin_password
```

Leave `JWT_SECRET` as it is. Both services read this one file. Git ignores it, so your password won't be committed.

## Run the project

You need three terminals, all starting in the `Quiz-Application` folder. Start them in this order.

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

The Avast fix makes Java use the Windows certificate list and keeps certificate checks on:

```powershell
$env:MAVEN_OPTS="-Djavax.net.ssl.trustStoreType=Windows-ROOT"
```

## Run the tests

From `auth-service` or `voting-service`:

```powershell
.\mvnw.cmd test
```

The tests use a temporary in-memory database, so they don't need PostgreSQL and don't touch your data.

## Known limits

- **Emails aren't verified.** Someone can sign in with an address they don't own, or vote again with a different address. Stopping that needs Google sign-in or emailed codes.
- **A mistyped email creates a new account,** because there's no signup step to catch it.
- **There's no password reset.** To reset a user, delete their row from `users` in pgAdmin. Their votes stay, and the next sign-in with that email sets a new password.
- **Sign-in attempts aren't rate limited.** Add a limit before putting this on the public internet.
- **Local use only for now.** A real deployment needs HTTPS and an updated `app.cors.allowed-origin`.

To change the polls, edit `PollSeeder.java`. It only runs when the `poll` table is empty, so changes apply to a new database.

## Ideas for improvement

None of these are built yet. Each section is in rough priority order, and effort is a rough guide: small is under a day, medium is a few days, and large is a week or more.

### Start here

These four give the most value for the effort:

1. **Docker Compose:** start everything with one command.
2. **Google sign-in:** make "one email, one vote" trustworthy.
3. **Admin page and closing dates:** run new polls without editing code.
4. **Tests on real PostgreSQL:** catch database problems the in-memory tests can't.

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
| Admin role and page | Create, edit and close polls from the website instead of editing `PollSeeder.java`. | Large |
| Closing dates | Gives each poll a clear end and final result. | Small |
| Shuffle the option order | Python is always listed first in its poll, and first place can attract extra votes. Shuffling for each voter reduces this. | Small |
| Live results | Update the bars as votes arrive, using Server-Sent Events. | Medium |
| Public results page | Let people see final results for closed polls and share a link without signing in. | Small |
| Change a vote until the poll closes | Votes are final today. This would forgive mistaken clicks. | Small |
| Results over time | Show a chart of how opinion changed. The `cast_at` column already stores the time of each vote. | Medium |

### Make it easier to run and maintain

| Idea | Why it helps | Effort |
|---|---|---|
| Docker Compose | Starts PostgreSQL, both services and the client with one command, without pgAdmin setup. | Small |
| Tests on real PostgreSQL with Testcontainers | The automated tests use H2, which doesn't behave exactly like PostgreSQL. | Small |
| Automatic checks with GitHub Actions | Runs the tests on every push. | Small |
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
