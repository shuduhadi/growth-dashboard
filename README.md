# Growth Dashboard

A personal growth tracker for daily check-ins, weekly reviews and yearly goals.

## Why I built it
I've started journals and trackers before and lost track of them. I'm building this one to be hard to abandon: a daily check-in takes under two minutes, and missing a day doesn't mean starting over.

Each year runs on its own template of goals and focus areas, so I can change the plan without rebuilding the app. Every year's history is kept, so I can look back and see how I've grown over time.

I'm also using it to practise building a secure Java backend from scratch, including the database, login, tests and deployment.

## Run it

Requires Java 21+ and Maven.

```bash
mvn compile exec:java
curl localhost:7070/health
```

## Status

In progress. Next: database and daily check-in.
