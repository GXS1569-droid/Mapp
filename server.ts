import express from 'express';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

const USER_AGENT = 'AuralisAudio/1.0 (https://auralis.audio)';
const MAX_DOWNLOAD_BYTES = 8 * 1024 * 1024;
const REQUEST_TIMEOUT_MS = 9000;

interface ArtworkCandidateDto {
  id: string;
  title: string;
  artist: string;
  album: string;
  previewUrl: string;
  downloadUrl: string;
  resolutionLabel: string;
  providerName: string;
  licenseAndTermsNote: string;
  releaseId?: string;
}

function cleanQueryParam(raw: unknown, maxLen = 120): string {
  if (typeof raw !== 'string') return '';
  return raw.replace(/[\r\n\t\0]/g, ' ').trim().slice(0, maxLen);
}

function escapeLucene(value: string): string {
  return value.replace(/([+\-!(){}\[\]^"~*?:\\/])/g, '\\$1').trim();
}

function isAllowedArtworkHost(hostname: string): boolean {
  const host = hostname.toLowerCase();
  if (
    host === 'localhost' ||
    /^\d{1,3}(\.\d{1,3}){3}$/.test(host) ||
    host.includes(':') ||
    host.endsWith('.local') ||
    host.endsWith('.internal')
  ) {
    return false;
  }
  return (
    host === 'coverartarchive.org' ||
    host === 'archive.org' ||
    host.endsWith('.archive.org') ||
    host.endsWith('.mzstatic.com')
  );
}

function assertAllowedArtworkUrl(rawUrl: string): URL {
  let parsed: URL;
  try {
    parsed = new URL(rawUrl);
  } catch {
    throw new Error('Invalid artwork URL.');
  }
  if (parsed.protocol !== 'https:') {
    throw new Error('Only HTTPS artwork URLs are permitted.');
  }
  if (parsed.username || parsed.password || (parsed.port && parsed.port !== '443')) {
    throw new Error('Unsupported URL credentials or port.');
  }
  if (!isAllowedArtworkHost(parsed.hostname)) {
    throw new Error(`Disallowed artwork host: ${parsed.hostname}`);
  }
  return parsed;
}

async function fetchMusicBrainzCandidates(
  artist: string,
  album: string,
  title: string
): Promise<ArtworkCandidateDto[]> {
  const parts: string[] = [];
  if (album) parts.push(`releasegroup:"${escapeLucene(album)}"`);
  else if (title) parts.push(`releasegroup:"${escapeLucene(title)}"`);
  if (artist) parts.push(`artist:"${escapeLucene(artist)}"`);
  const query = parts.join(' AND ') || escapeLucene(title);
  if (!query) return [];

  const url = `https://musicbrainz.org/ws/2/release-group?query=${encodeURIComponent(query)}&fmt=json&limit=8`;
  const resp = await fetch(url, {
    headers: {
      'User-Agent': USER_AGENT,
      Accept: 'application/json',
    },
    signal: AbortSignal.timeout(REQUEST_TIMEOUT_MS),
  });
  if (!resp.ok) {
    throw new Error(`MusicBrainz HTTP ${resp.status}`);
  }
  const data = (await resp.json()) as {
    'release-groups'?: Array<{
      id?: string;
      title?: string;
      'artist-credit'?: Array<{ name?: string }>;
    }>;
  };
  const groups = data['release-groups'] ?? [];
  const results: ArtworkCandidateDto[] = [];
  for (const rg of groups) {
    if (!rg.id) continue;
    const rgTitle = rg.title || 'Unknown Release';
    const creditArtist = rg['artist-credit']?.[0]?.name || artist || 'Various Artists';
    results.push({
      id: `caa_${rg.id}`,
      title: rgTitle,
      artist: creditArtist,
      album: rgTitle,
      previewUrl: `https://coverartarchive.org/release-group/${rg.id}/front-500`,
      downloadUrl: `https://coverartarchive.org/release-group/${rg.id}/front-1200`,
      resolutionLabel: 'Up to 1200×1200',
      providerName: 'MusicBrainz & Cover Art Archive',
      licenseAndTermsNote: 'Cover Art Archive / MusicBrainz open metadata · Attribution preserved',
      releaseId: rg.id,
    });
  }
  return results;
}

async function fetchItunesCandidates(term: string): Promise<ArtworkCandidateDto[]> {
  if (!term) return [];
  const url = `https://itunes.apple.com/search?term=${encodeURIComponent(term)}&media=music&entity=album&limit=8`;
  const resp = await fetch(url, {
    headers: {
      'User-Agent': USER_AGENT,
      Accept: 'application/json',
    },
    signal: AbortSignal.timeout(REQUEST_TIMEOUT_MS),
  });
  if (!resp.ok) {
    throw new Error(`iTunes Search HTTP ${resp.status}`);
  }
  const data = (await resp.json()) as {
    results?: Array<{
      collectionId?: number;
      collectionName?: string;
      artistName?: string;
      artworkUrl100?: string;
    }>;
  };
  const items = data.results ?? [];
  const results: ArtworkCandidateDto[] = [];
  for (let i = 0; i < items.length; i++) {
    const item = items[i];
    if (!item.artworkUrl100 || !item.artworkUrl100.startsWith('https://')) continue;
    const previewUrl = item.artworkUrl100.replace('100x100bb', '500x500bb');
    const downloadUrl = item.artworkUrl100.replace('100x100bb', '1000x1000bb');
    const albumName = item.collectionName || 'Album';
    const artistName = item.artistName || 'Artist';
    const cid = item.collectionId ?? i;
    results.push({
      id: `itunes_${cid}`,
      title: albumName,
      artist: artistName,
      album: albumName,
      previewUrl,
      downloadUrl,
      resolutionLabel: '1000×1000',
      providerName: 'Apple iTunes Search API',
      licenseAndTermsNote: 'Artwork provided via official iTunes Search API · Personal offline cache',
      releaseId: String(cid),
    });
  }
  return results;
}

async function fetchValidatedImageBytes(initialUrl: string): Promise<{ buffer: Buffer; contentType: string }> {
  let currentUrl = assertAllowedArtworkUrl(initialUrl).toString();
  for (let hop = 0; hop < 4; hop++) {
    const resp = await fetch(currentUrl, {
      redirect: 'manual',
      headers: {
        'User-Agent': USER_AGENT,
        Accept: 'image/*',
      },
      signal: AbortSignal.timeout(REQUEST_TIMEOUT_MS),
    });

    if (resp.status >= 300 && resp.status < 400) {
      const loc = resp.headers.get('location');
      if (!loc) {
        throw new Error('Redirect response missing Location header.');
      }
      const nextUrl = new URL(loc, currentUrl).toString();
      currentUrl = assertAllowedArtworkUrl(nextUrl).toString();
      continue;
    }

    if (!resp.ok) {
      throw new Error(`Upstream artwork server returned HTTP ${resp.status}`);
    }

    const contentType = resp.headers.get('content-type') || '';
    if (!contentType.toLowerCase().startsWith('image/')) {
      throw new Error('Upstream response is not a valid image.');
    }

    const declaredLen = Number(resp.headers.get('content-length') || '0');
    if (declaredLen > MAX_DOWNLOAD_BYTES) {
      throw new Error('Artwork exceeds 8 MB size limit.');
    }

    const arrayBuf = await resp.arrayBuffer();
    if (arrayBuf.byteLength === 0 || arrayBuf.byteLength > MAX_DOWNLOAD_BYTES) {
      throw new Error('Artwork image size is invalid.');
    }
    return {
      buffer: Buffer.from(arrayBuf),
      contentType: contentType.split(';')[0].trim(),
    };
  }
  throw new Error('Too many artwork redirects.');
}

async function startServer() {
  const app = express();

  app.get('/api/artwork/search', async (req, res) => {
    const rawTitle = cleanQueryParam(req.query.title);
    const rawArtist = cleanQueryParam(req.query.artist);
    const rawAlbum = cleanQueryParam(req.query.album);

    const ignoreArtist = /^(local file|unknown artist)$/i.test(rawArtist) ? '' : rawArtist;
    const ignoreAlbum = /^(device storage|unknown album|browser local library)$/i.test(rawAlbum)
      ? ''
      : rawAlbum;

    const combinedQuery = [ignoreArtist, ignoreAlbum || rawTitle].filter(Boolean).join(' ').trim();
    if (!combinedQuery) {
      res.status(400).json({ error: 'Enter an artist, album, or song title to search.' });
      return;
    }

    try {
      const [mbOutcome, itunesOutcome] = await Promise.allSettled([
        fetchMusicBrainzCandidates(ignoreArtist, ignoreAlbum, rawTitle),
        fetchItunesCandidates(combinedQuery),
      ]);

      const merged: ArtworkCandidateDto[] = [];
      const seen = new Set<string>();
      for (const outcome of [mbOutcome, itunesOutcome]) {
        if (outcome.status === 'fulfilled') {
          for (const item of outcome.value) {
            if (!seen.has(item.downloadUrl)) {
              seen.add(item.downloadUrl);
              merged.push(item);
            }
          }
        }
      }

      if (
        merged.length === 0 &&
        mbOutcome.status === 'rejected' &&
        itunesOutcome.status === 'rejected'
      ) {
        res.status(502).json({
          error: 'Unable to reach public artwork metadata providers (MusicBrainz / iTunes).',
        });
        return;
      }

      res.json({ candidates: merged });
    } catch (err) {
      res.status(500).json({
        error: err instanceof Error ? err.message : 'Artwork search failed.',
      });
    }
  });

  app.get('/api/artwork/download', async (req, res) => {
    const rawUrl = cleanQueryParam(req.query.url, 1024);
    if (!rawUrl) {
      res.status(400).json({ error: 'Missing url query parameter.' });
      return;
    }

    try {
      assertAllowedArtworkUrl(rawUrl);
    } catch (err) {
      res.status(403).json({ error: err instanceof Error ? err.message : 'Disallowed URL.' });
      return;
    }

    try {
      const { buffer, contentType } = await fetchValidatedImageBytes(rawUrl);
      res.setHeader('Content-Type', contentType);
      res.setHeader('Cache-Control', 'public, max-age=86400');
      res.setHeader('X-Content-Type-Options', 'nosniff');
      res.send(buffer);
    } catch (err) {
      res.status(502).json({
        error: err instanceof Error ? err.message : 'Failed to fetch artwork image.',
      });
    }
  });

  if (process.env.NODE_ENV === 'production') {
    const distDir = path.resolve(__dirname, 'dist');
    app.use(express.static(distDir));
    app.get('*', (_req, res) => {
      const indexFile = path.join(distDir, 'index.html');
      if (fs.existsSync(indexFile)) {
        res.sendFile(indexFile);
      } else {
        res.status(404).send('Production build not found.');
      }
    });
  } else {
    const { createServer: createViteServer } = await import('vite');
    const vite = await createViteServer({
      server: { middlewareMode: true },
      appType: 'spa',
    });
    app.use(vite.middlewares);
  }

  const port = Number(process.env.PORT) || 3000;
  app.listen(port, '0.0.0.0', () => {
    console.log(`Auralis server listening on http://0.0.0.0:${port}`);
  });
}

startServer().catch((err) => {
  console.error('Failed to start Auralis server:', err);
  process.exit(1);
});
