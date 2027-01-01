# Bloom365

A private growth tracker with a daily check-in that takes under two minutes.

![The dashboard in dark mode, with sample data](docs/dark.png)

## A look inside

All the data in these pictures is made up.

<p>
  <img src="docs/garden.jpg" alt="The garden, where every check-in grows a flower" width="49%">
  <img src="docs/overview.jpg" alt="The Overview page" width="49%">
  <img src="docs/pages.jpg" alt="Some of the pages in the app" width="49%">
  <img src="docs/colours.jpg" alt="The five colour sets" width="49%">
</p>

## Why I built it

I've started journals and trackers before and lost track of them. I'm building this one to be hard to abandon: a daily check-in takes under two minutes, and missing a day doesn't mean starting over.

Each year runs on its own template of goals and focus areas, so I can change the plan without rebuilding the app. Every year's history is kept, so I can look back and see how I've grown over time.

I'm also using it to practise building a secure Java backend from scratch, including the database, login, tests and deployment.

## What it does

- **Daily check-in:** devotional (optional), area, time spent and an optional note
- **Time chart:** minutes per area for the month, the year or all years
- **Calendar:** see each day, and fill in one you missed
- **Goals:** for a month or the whole year, and the app asks what to do with unfinished ones
- **Monthly reflection:** a 1 to 5 score for each area and four questions
- **Year setup:** title, principle, vision, mission, areas, a theme for each quarter and a letter to yourself
- **A new year:** choose what to bring over, and switch back to any past year
- **Planner:** a focus for each weekday, three priorities a week, daily tasks and important dates
- **Habits:** your own, with how many times a week, and one tap to tick
- **Journal:** dated entries with an area, and search
- **Faith:** a reading plan by quarter, passages studied, prayers and church notes. Each person can turn this and the devotional off
- **Career:** job applications with follow-up dates, skills, certifications, projects and interview notes
- **Finances:** income and expenses by category, budget against actual, savings goals and debts, in rand
- **Wellbeing:** mood, energy, sleep, movement, and what triggered or helped you
- **Reviews:** weekly, quarterly and yearly, next to the monthly reflection
- **Progress:** time, scores, goals, habits and savings, year beside year
- **Download:** a whole year as one file, from Year setup
- **Kind streaks:** one missed day a week is forgiven, your best streak is kept, and it never shows a zero
- **A garden:** every check-in of the year is a flower, and flowers never disappear
- **A new quote every day** on the Overview
- **Five colour sets:** Ember, Dusk, Bloom, Ocean and Forest
- **Light and dark mode,** on a phone or a laptop
- **Accounts by invite:** share a link, and each person gets their own private space
- **Your data:** download everything, or delete your account

<img src="docs/light.png" alt="The dashboard in light mode, with sample data" width="68%"> <img src="docs/phone.png" alt="The check-in on a phone" width="21%">

## How it's built

| Part | Choice |
|---|---|
| Backend | Java 21, Javalin |
| Database | PostgreSQL, Flyway migrations, HikariCP |
| Frontend | HTML, CSS and JavaScript, no framework |
| Runs as | A systemd service, reached over a private network or through HTTPS |

### Areas and pillars

An **area**, like Career, stays the same every year. A **pillar** is what I call that area in one year's plan. The time chart adds up by area, so renaming a pillar next year doesn't break the comparison with this year.

### Security

- Every route needs a login unless it's on a short public list, so new pages are locked by default
- Each person's data is read and changed through repositories tied to their account, and tests try to reach someone else's data through every kind of route
- What people type is encrypted (AES-256-GCM) before it reaches the database, and tied to their account. Dates, minutes, scores, ticks, reminder settings and email addresses are not. The key is `DATA_KEY` in `.env`, so whoever runs the server could still open it
- The invite link is random, can be turned off, and lets in at most 50 people
- The password is stored as a bcrypt hash, and five wrong guesses lock the login for a minute
- Changing the password gives a one-time recovery code, and logs out other devices
- The session ID changes at login, and the cookie is `HttpOnly` and `SameSite=Lax`
- Database queries use prepared statements, and notes are shown as text, never as HTML
- Nightly backups are encrypted before they are written to disk

Sign in with Google and running it as a website on Oracle Cloud: see [docs/oracle.md](docs/oracle.md).

## Run it

You need Java 21+, Maven and PostgreSQL.

1. Create a database user and a database:

   ```bash
   sudo -iu postgres createuser --pwprompt growth
   sudo -iu postgres createdb -O growth growth_dashboard
   ```

2. Make a password hash for the login:

   ```bash
   mvn -q compile exec:java -Dexec.mainClass=dev.shudu.growth.HashPassword
   ```

3. Create a `.env` file, with the line from step 2. Make `DATA_KEY` once with `openssl rand -base64 32` and never change it, because nobody can read their entries without it:

   ```
   DB_URL=jdbc:postgresql://localhost:5432/growth_dashboard
   DB_USER=growth
   DB_PASSWORD='your-database-password'
   APP_PASSWORD_HASH='...'
   DATA_KEY='...'
   ```

4. Start it. The tables are created the first time:

   ```bash
   set -a; source .env; set +a
   mvn compile exec:java
   ```

5. In a second terminal, load the example plan:

   ```bash
   psql -h localhost -U growth growth_dashboard -f examples/plan.sql
   ```

6. Open <http://localhost:7070/?date=2027-01-14>. The `date` part lets you try any day.

## Accounts

The first account belongs to whoever runs the app. It is the only one with a password. To let others in, set up Sign in with Google ([docs/oracle.md](docs/oracle.md)), then open **Invite people** in the menu, make a link and send it. They join with their Google account. Making a new link or turning it off doesn't affect people who already joined.

`/privacy.html` tells people what is kept and who can see it. Keep it true if you change how the app is run, and put your own name and email there if you run your own copy. New people have to agree to it, and say they are 18 or older, before they join.

## Password

The password in `.env` is only the first one. Change it under **Account** in the menu, and write down the recovery code it shows. If you forget the password, use **Forgot password?** on the login page, with your recovery code or **Reset with Google**. If the code is lost too, run `./scripts/reset-password.sh` on the laptop.

## Your name and birthday

The app asks for them when you first start, and you can change them in Year setup. On your birthday the Overview wishes you a happy one.

## Daily reminder

The app can send "Two minutes for today's check-in?" to your phone if you have not checked in. Turn it on under **Account**, pick a time, and follow the steps there to add the topic to the free **ntfy** app. Each person has their own.

`NTFY_TOPIC` and `REMINDER_TIME` in `.env` still work for the person who runs the app, until they change the reminder under **Account**.

## Tests

The tests run on every push. To run them yourself, make an empty database whose name ends in `_test`. The tests wipe it.

```bash
sudo -iu postgres createdb -O growth growth_test
set -a; source .env; set +a
TEST_DB_URL=jdbc:postgresql://localhost:5432/growth_test mvn test
```
