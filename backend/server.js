import { createServer } from "node:http";
import { pathToFileURL } from "node:url";

const USAJOBS_SEARCH_URL = "https://data.usajobs.gov/api/search";

function sendJson(response, status, body) {
  response.writeHead(status, { "Content-Type": "application/json; charset=utf-8" });
  response.end(JSON.stringify(body));
}

function getText(value) {
  return typeof value === "string" ? value : "";
}

function normalizeJob(item) {
  const descriptor = item?.MatchedObjectDescriptor ?? {};
  const remuneration = Array.isArray(descriptor.PositionRemuneration)
    ? descriptor.PositionRemuneration[0]
    : undefined;
  const applyUri = Array.isArray(descriptor.ApplyURI)
    ? descriptor.ApplyURI[0]
    : descriptor.ApplyURI;

  return {
    title: getText(descriptor.PositionTitle),
    organization: getText(descriptor.OrganizationName),
    location: getText(descriptor.PositionLocationDisplay),
    salary: getText(remuneration?.Description),
    closeDate: getText(descriptor.ApplicationCloseDate),
    url: getText(applyUri) || getText(descriptor.PositionURI),
  };
}

export function createAppServer({
  fetchImpl = globalThis.fetch,
  env = process.env,
} = {}) {
  return createServer(async (request, response) => {
    const requestUrl = new URL(request.url ?? "/", "http://localhost");

    if (request.method === "GET" && requestUrl.pathname === "/health") {
      sendJson(response, 200, { status: "ok" });
      return;
    }

    if (request.method !== "GET" || requestUrl.pathname !== "/api/jobs") {
      sendJson(response, 404, { error: "Not found" });
      return;
    }

    const keyword = (requestUrl.searchParams.get("keyword") ?? "").trim();
    const location = (requestUrl.searchParams.get("location") ?? "").trim();
    const pageText = requestUrl.searchParams.get("page") ?? "1";
    const page = Number(pageText);

    if (keyword.length > 100 || location.length > 100) {
      sendJson(response, 400, { error: "Keyword and location must be 100 characters or fewer." });
      return;
    }
    if (!keyword && !location) {
      sendJson(response, 400, { error: "Enter a job keyword or location to search." });
      return;
    }
    if (!Number.isInteger(page) || page < 1 || page > 100) {
      sendJson(response, 400, { error: "Page must be a whole number from 1 to 100." });
      return;
    }
    if (!env.USAJOBS_API_KEY || !env.USAJOBS_USER_AGENT) {
      sendJson(response, 503, { error: "The USAJOBS service is not configured." });
      return;
    }

    const upstreamUrl = new URL(USAJOBS_SEARCH_URL);
    if (keyword) upstreamUrl.searchParams.set("Keyword", keyword);
    if (location) upstreamUrl.searchParams.set("LocationName", location);
    upstreamUrl.searchParams.set("Page", String(page));
    upstreamUrl.searchParams.set("ResultsPerPage", "10");

    let upstreamResponse;
    try {
      upstreamResponse = await fetchImpl(upstreamUrl, {
        headers: {
          Accept: "application/json",
          "Authorization-Key": env.USAJOBS_API_KEY,
          "User-Agent": env.USAJOBS_USER_AGENT,
        },
        signal: AbortSignal.timeout(15_000),
      });
    } catch (error) {
      console.error("USAJOBS request failed:", error);
      sendJson(response, 502, { error: "Could not reach USAJOBS. Please try again." });
      return;
    }

    if (!upstreamResponse.ok) {
      console.error(`USAJOBS returned HTTP ${upstreamResponse.status}.`);
      sendJson(response, 502, { error: "USAJOBS could not complete the search. Please try again." });
      return;
    }

    let payload;
    try {
      payload = await upstreamResponse.json();
    } catch (error) {
      console.error("USAJOBS returned invalid JSON:", error);
      sendJson(response, 502, { error: "USAJOBS returned an unreadable response." });
      return;
    }

    const searchResult = payload?.SearchResult ?? {};
    const items = Array.isArray(searchResult.SearchResultItems)
      ? searchResult.SearchResultItems
      : [];
    const total = Number(searchResult.SearchResultCountAll ?? searchResult.SearchResultCount ?? 0);

    sendJson(response, 200, {
      jobs: items.map(normalizeJob),
      total: Number.isFinite(total) ? total : 0,
    });
  });
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  const port = Number(process.env.PORT ?? 3000);
  if (!Number.isInteger(port) || port < 1 || port > 65535) {
    throw new Error("PORT must be a whole number from 1 to 65535.");
  }

  const host = process.env.HOST ?? "127.0.0.1";
  createAppServer().listen(port, host, () => {
    console.log(`King Jobs API listening on port ${port}.`);
  });
}
