import { SearchConfig, Source } from '../types/models';

function domainOf(url: string): string {
  try {
    return new URL(url).hostname.replace(/^www\./, '');
  } catch {
    return '';
  }
}

export async function searchTavily(query: string, apiKey: string, limit = 6, signal?: AbortSignal): Promise<Source[]> {
  const resp = await fetch('https://api.tavily.com/search', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      Authorization: `Bearer ${apiKey.trim()}`,
    },
    signal,
    body: JSON.stringify({
      query,
      max_results: limit,
      search_depth: 'basic',
    }),
  });
  if (!resp.ok) {
    throw new Error(`Tavily HTTP ${resp.status}`);
  }
  const data = await resp.json();
  const list = Array.isArray(data.results) ? data.results : [];
  return list
    .filter((r: { url?: string }) => Boolean(r.url))
    .map((r: { title?: string; url: string; content?: string; published_date?: string }, i: number) => ({
      index: i + 1,
      title: r.title?.trim() || r.url,
      url: r.url,
      snippet: (r.content ?? '').slice(0, 420),
      domain: domainOf(r.url),
      date: r.published_date ?? '',
    }));
}

export async function searchFallbackWeb(query: string, limit = 6, signal?: AbortSignal): Promise<Source[]> {
  const results: Source[] = [];
  const encoded = encodeURIComponent(query);

  // 1. DuckDuckGo Instant Answer (best-effort)
  try {
    const ddgResp = await fetch(
      `https://api.duckduckgo.com/?q=${encoded}&format=json&no_html=1&skip_disambig=1`,
      { signal },
    );
    if (ddgResp.ok) {
      const obj = await ddgResp.json();
      if (obj.AbstractText && obj.AbstractURL) {
        results.push({
          index: results.length + 1,
          title: obj.Heading || query,
          url: obj.AbstractURL,
          snippet: obj.AbstractText,
          domain: domainOf(obj.AbstractURL),
        });
      }
      if (Array.isArray(obj.RelatedTopics)) {
        for (const t of obj.RelatedTopics.slice(0, 3)) {
          if (t.FirstURL && t.Text) {
            results.push({
              index: results.length + 1,
              title: String(t.Text).split(' - ')[0].slice(0, 80),
              url: t.FirstURL,
              snippet: t.Text,
              domain: domainOf(t.FirstURL),
            });
          }
        }
      }
    }
  } catch {
    // ignore CORS or network errors on DDG
  }

  // 2. Wikipedia CORS-enabled search API (uz -> en fallback)
  for (const lang of ['uz', 'en']) {
    if (results.length >= limit) break;
    try {
      const url = `https://${lang}.wikipedia.org/w/api.php?action=query&list=search&srsearch=${encoded}&utf8=&format=json&origin=*&srlimit=4`;
      const resp = await fetch(url, { signal });
      if (!resp.ok) continue;
      const data = await resp.json();
      const items = data?.query?.search ?? [];
      for (const item of items) {
        const title = String(item.title ?? '').trim();
        if (!title) continue;
        const pageUrl = `https://${lang}.wikipedia.org/wiki/${encodeURIComponent(title.replace(/ /g, '_'))}`;
        if (results.some((r) => r.url === pageUrl)) continue;
        const cleanSnippet = String(item.snippet ?? '')
          .replace(/<[^>]+>/g, ' ')
          .replace(/\s+/g, ' ')
          .trim();
        results.push({
          index: results.length + 1,
          title,
          url: pageUrl,
          snippet: cleanSnippet,
          domain: `${lang}.wikipedia.org`,
        });
      }
    } catch {
      // ignore
    }
  }

  return results.slice(0, limit).map((s, idx) => ({ ...s, index: idx + 1 }));
}

export async function runWebSearch(
  queries: string[],
  searchConfig: SearchConfig,
  fallbackEnabled: boolean,
  limit = 6,
  signal?: AbortSignal,
): Promise<Source[]> {
  const merged: Source[] = [];
  const seenUrls = new Set<string>();

  for (const q of queries) {
    if (signal?.aborted) break;
    let found: Source[] = [];
    if (searchConfig.provider === 'TAVILY' && searchConfig.tavilyApiKey.trim()) {
      try {
        found = await searchTavily(q, searchConfig.tavilyApiKey, limit, signal);
      } catch {
        if (fallbackEnabled) {
          found = await searchFallbackWeb(q, limit, signal);
        }
      }
    } else if (fallbackEnabled) {
      found = await searchFallbackWeb(q, limit, signal);
    }

    for (const s of found) {
      if (!seenUrls.has(s.url)) {
        seenUrls.add(s.url);
        merged.push({ ...s, index: merged.length + 1 });
      }
    }
    if (merged.length >= limit) break;
  }

  return merged.slice(0, limit);
}
