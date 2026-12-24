import assert from "node:assert/strict";
import { afterEach, test } from "node:test";
import { createAppServer } from "./server.js";

const servers = new Set();

async function startServer(options) {
  const server = createAppServer(options);
  servers.add(server);
  await new Promise((resolve) => server.listen(0, "127.0.0.1", resolve));
  const address = server.address();
  return `http://127.0.0.1:${address.port}`;
}

afterEach(async () => {
  await Promise.all([...servers].map((server) => new Promise((resolve, reject) => {
    server.close((error) => error ? reject(error) : resolve());
  })));
  servers.clear();
});

test("validates empty searches and missing API credentials", async () => {
  const missingCredentialsUrl = await startServer({ env: {} });

  const emptySearch = await fetch(`${missingCredentialsUrl}/api/jobs`);
  assert.equal(emptySearch.status, 400);
  assert.match((await emptySearch.json()).error, /keyword or location/);

  const missingCredentials = await fetch(`${missingCredentialsUrl}/api/jobs?keyword=teacher`);
  assert.equal(missingCredentials.status, 503);
});

test("forwards search filters and returns normalized job listings", async () => {
  let upstreamUrl;
  let upstreamHeaders;
  const baseUrl = await startServer({
    env: { USAJOBS_API_KEY: "test-key", USAJOBS_USER_AGENT: "test@example.com" },
    fetchImpl: async (url, options) => {
      upstreamUrl = new URL(url);
      upstreamHeaders = options.headers;
      return new Response(JSON.stringify({
        SearchResult: {
          SearchResultCountAll: "1",
          SearchResultItems: [{
            MatchedObjectDescriptor: {
              PositionTitle: "Park Ranger",
              OrganizationName: "National Park Service",
              PositionLocationDisplay: "Yellowstone, Wyoming",
              PositionRemuneration: [{ Description: "$50,000 to $60,000 per year" }],
              ApplicationCloseDate: "2026-12-31",
              ApplyURI: ["https://www.usajobs.gov/job/123"],
            },
          }],
        },
      }), { status: 200 });
    },
  });

  const response = await fetch(`${baseUrl}/api/jobs?keyword=park%20ranger&location=Wyoming&page=2`);
  assert.equal(response.status, 200);
  assert.deepEqual(await response.json(), {
    jobs: [{
      title: "Park Ranger",
      organization: "National Park Service",
      location: "Yellowstone, Wyoming",
      salary: "$50,000 to $60,000 per year",
      closeDate: "2026-12-31",
      url: "https://www.usajobs.gov/job/123",
    }],
    total: 1,
  });
  assert.equal(upstreamUrl.searchParams.get("Keyword"), "park ranger");
  assert.equal(upstreamUrl.searchParams.get("LocationName"), "Wyoming");
  assert.equal(upstreamUrl.searchParams.get("Page"), "2");
  assert.equal(upstreamHeaders["Authorization-Key"], "test-key");
  assert.equal(upstreamHeaders["User-Agent"], "test@example.com");
});

test("reports upstream failures without exposing provider response details", async () => {
  const baseUrl = await startServer({
    env: { USAJOBS_API_KEY: "test-key", USAJOBS_USER_AGENT: "test@example.com" },
    fetchImpl: async () => new Response("private provider details", { status: 503 }),
  });

  const response = await fetch(`${baseUrl}/api/jobs?keyword=teacher`);
  assert.equal(response.status, 502);
  assert.doesNotMatch(JSON.stringify(await response.json()), /private provider details/);
});
