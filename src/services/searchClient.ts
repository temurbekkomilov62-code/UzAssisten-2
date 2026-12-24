import { StorageService } from './storage';
import type { Source } from '../types/models';

async function searchTavily(query: string, apiKey: string, maxResults = 6): Promise<Source[]> {
  const resp = await fetch('https://api.tavily.com/search', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      api_key: apiKey,
      query,
      max_results: maxResults,
      search_depth: 'basic',
    }),
  });
  if (!resp.ok) throw new Error(`Tavily HTTP ${resp.status}`);
  const data = await resp.json();
  const results = Array.isArray(data.results) ? data.results : [];
  return results.map((r: Record<string, unknown>, idx: number) => {
    const url = String(r.url || '');
    let domain = 'web';
    try {
      domain = new URL(url).hostname.replace(/^www\./, '');
    } catch {
      // ignore
    }
    return {
      index: idx + 1,
      title: String(r.title || url),
      url,
      domain,
      snippet: String(r.content || ''),
      date: String(r.published_date || ''),
    };
  });
}

async function searchWikipedia(query: string, maxResults = 4): Promise<Source[]> {
  const endpoints = [
    `https://uz.wikipedia.org/w/api.php?action=query&list=search&srsearch=${encodeURIComponent(query)}&utf8=&format=json&origin=*&srlimit=${maxResults}`,
    `https://en.wikipedia.org/w/api.php?action=query&list=search&srsearch=${encodeURIComponent(query)}&utf8=&format=json&origin=*&srlimit=${maxResults}`,
  ];
  const collected: Source[] = [];
  for (const endpoint of endpoints) {
    try {
      const resp = await fetch(endpoint);
      if (!resp.ok) continue;
      const json = await resp.json();
      const items = json?.query?.search || [];
      const host = new URL(endpoint).hostname;
      items.forEach((item: Record<string, unknown>) => {
        const title = String(item.title || '');
        const snippet = String(item.snippet || '').replace(/<[^>]+>/g, '');
        if (!title) return;
        collected.push({
          index: collected.length + 1,
          title,
          url: `https://${host}/wiki/${encodeURIComponent(title.replace(/\s+/g, '_'))}`,
          domain: host,
          snippet,
          date: '',
        });
      });
      if (collected.length >= maxResults) break;
    } catch {
      // ignore offline wikipedia error
    }
  }
  return collected.slice(0, maxResults);
}

export const SearchClient = {
  async search(query: string, maxResults = 6): Promise<Source[]> {
    const { tavilyApiKey } = StorageService.getSearchConfig();
    if (tavilyApiKey.trim()) {
      try {
        const res = await searchTavily(query, tavilyApiKey.trim(), maxResults);
        if (res.length > 0) return res;
      } catch {
        // fall through to Wikipedia fallback
      }
    }
    return searchWikipedia(query, maxResults);
  },
};
