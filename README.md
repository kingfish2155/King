# King Jobs

A small Android app for finding official U.S. federal job listings on USAJOBS.
Searches go through a Node.js backend so the USAJOBS API key stays off the
phone and out of the repository. Searching is free; applications are completed
on the official USAJOBS website.

## Requirements

- Node.js 20 or newer
- JDK 17 and Android SDK Platform 35 to build the Android app
- A USAJOBS API key and the email address registered with it

## Run the backend

From the repository root, set credentials in your shell (never commit them):

```sh
export USAJOBS_API_KEY="your-api-key"
export USAJOBS_USER_AGENT="you@example.com"
node backend/server.js
```

The backend listens on `127.0.0.1:3000` by default. Override it with `PORT`
and `HOST` if needed.
`GET /health` checks that the service is running; `GET /api/jobs?keyword=...&location=...`
searches USAJOBS.

## Deploy the backend to Render

Connect this repository to Render and deploy the `render.yaml` Blueprint.
During setup, enter `USAJOBS_API_KEY` and `USAJOBS_USER_AGENT` as Render
environment variables. Do not put either value in source code or commit it.
After deployment, set the GitHub Actions repository variable
`JOBS_API_BASE_URL` to the backend's HTTPS URL.

## Build checks and Play Store preparation

GitHub Actions runs backend tests and builds the Android debug app on pushes
and pull requests. The app's privacy policy is in `privacy-policy.md`; publish
it at a stable public URL before submitting the Play Store listing.

A production Play Store release additionally requires a signed Android App
Bundle, Play Console listing assets and disclosures, and a Play Console
service account. Those credentials must be configured in GitHub/Play Console;
they are not stored in this repository.

## Run the Android app

Open the `android` directory in Android Studio and run the `app` configuration
on an emulator. The default API URL, `http://10.0.2.2:3000`, reaches a backend
running on the development computer from the Android emulator. For a physical
device or deployed backend, set `jobsApiBaseUrl` in `android/gradle.properties`
to the backend URL. Use HTTPS for deployed services. If deploying the backend,
bind it to the host required by the platform and configure rate limiting before
making it public.

The debug build permits cleartext HTTP for local emulator development; release
builds require HTTPS.

## Checks

Run backend tests with:

```sh
node --test backend/server.test.js
```

## Scope and safety

This MVP searches federal listings only; it does not promise employment or
income, collect applications, or charge users. Confirm details and deadlines
on USAJOBS before applying, and never pay someone to apply for a federal job.
