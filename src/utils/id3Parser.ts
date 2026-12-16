import { LyricLine } from '../types';

export interface ParsedAudioMeta {
  title?: string;
  artist?: string;
  album?: string;
  coverUrl?: string;
  lyrics?: LyricLine[];
}

const FALLBACK_GRADIENTS: [string, string][] = [
  ['#1E40AF', '#38BDF8'],
  ['#4338CA', '#818CF8'],
  ['#6D28D9', '#C084FC'],
  ['#0F766E', '#34D399'],
  ['#9D174D', '#F472B6'],
  ['#1D4ED8', '#60A5FA'],
  ['#B45309', '#FBBF24'],
];

function hashString(input: string): number {
  let h = 2166136261;
  for (let i = 0; i < input.length; i++) {
    h ^= input.charCodeAt(i);
    h = Math.imul(h, 16777619);
  }
  return Math.abs(h);
}

/**
 * Generates an inline SVG Liquid Glass cover unique to each track
 * when the local audio file has no embedded ID3 picture.
 */
export function generateTrackFallbackCover(title: string, subtitle = ''): string {
  const safeTitle = title.trim() || 'Luma';
  const hash = hashString(`${safeTitle}:${subtitle}`);
  const [c1, c2] = FALLBACK_GRADIENTS[hash % FALLBACK_GRADIENTS.length];
  const initial = safeTitle.charAt(0).toUpperCase();
  const svg = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 240 240">
    <defs>
      <linearGradient id="g" x1="0%" y1="0%" x2="100%" y2="100%">
        <stop offset="0%" stop-color="${c1}"/>
        <stop offset="100%" stop-color="${c2}"/>
      </linearGradient>
    </defs>
    <rect width="240" height="240" rx="36" fill="url(#g)"/>
    <circle cx="188" cy="52" r="76" fill="rgba(255,255,255,0.16)"/>
    <circle cx="52" cy="194" r="64" fill="rgba(10,18,42,0.22)"/>
    <circle cx="120" cy="120" r="46" fill="rgba(255,255,255,0.14)" stroke="rgba(255,255,255,0.35)" stroke-width="2"/>
    <text x="120" y="136" text-anchor="middle" font-family="system-ui,sans-serif" font-size="48" font-weight="700" fill="rgba(255,255,255,0.92)">${escapeXml(initial)}</text>
  </svg>`;
  return `data:image/svg+xml;charset=utf-8,${encodeURIComponent(svg)}`;
}

function escapeXml(str: string): string {
  return str
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;');
}

export function parseLrcContent(content: string): LyricLine[] {
  const lines: LyricLine[] = [];
  const regex = /\[(\d{1,2}):(\d{2})(?:\.(\d{1,3}))?](.*)/;
  for (const raw of content.split(/\r?\n/)) {
    const match = raw.trim().match(regex);
    if (!match) continue;
    const min = Number(match[1]) || 0;
    const sec = Number(match[2]) || 0;
    const frac = match[3] || '';
    const msPart =
      frac.length === 1
        ? Number(frac) * 0.1
        : frac.length === 2
        ? Number(frac) * 0.01
        : frac.length === 3
        ? Number(frac) * 0.001
        : 0;
    const text = (match[4] || '').trim();
    if (text) {
      lines.push({ timeSec: min * 60 + sec + msPart, text });
    }
  }
  return lines.sort((a, b) => a.timeSec - b.timeSec);
}

function decodeTextFrame(bytes: Uint8Array): string {
  if (bytes.length === 0) return '';
  const encoding = bytes[0];
  const payload = bytes.slice(1);
  try {
    if (encoding === 0) {
      return new TextDecoder('iso-8859-1').decode(payload).replace(/\0+$/, '').trim();
    }
    if (encoding === 1) {
      return new TextDecoder('utf-16').decode(payload).replace(/\0+$/, '').trim();
    }
    if (encoding === 2) {
      return new TextDecoder('utf-16be').decode(payload).replace(/\0+$/, '').trim();
    }
    return new TextDecoder('utf-8').decode(payload).replace(/\0+$/, '').trim();
  } catch {
    return new TextDecoder().decode(payload).replace(/\0+$/, '').trim();
  }
}

function parseApicFrame(bytes: Uint8Array, isV22: boolean): string | undefined {
  if (bytes.length < 6) return undefined;
  let mime = 'image/jpeg';
  let idx = 1;

  if (isV22) {
    const fmt = String.fromCharCode(bytes[1], bytes[2], bytes[3]).toUpperCase();
    mime = fmt === 'PNG' ? 'image/png' : 'image/jpeg';
    idx = 4;
  } else {
    let mimeEnd = idx;
    while (mimeEnd < bytes.length && bytes[mimeEnd] !== 0) mimeEnd++;
    const parsedMime = new TextDecoder('iso-8859-1').decode(bytes.slice(idx, mimeEnd)).trim();
    if (parsedMime) mime = parsedMime;
    idx = mimeEnd + 1;
  }

  if (idx >= bytes.length) return undefined;
  idx += 1; // skip picture type byte

  const enc = bytes[0];
  if (enc === 1 || enc === 2) {
    while (idx + 1 < bytes.length && !(bytes[idx] === 0 && bytes[idx + 1] === 0)) {
      idx += 2;
    }
    idx += 2;
  } else {
    while (idx < bytes.length && bytes[idx] !== 0) idx++;
    idx += 1;
  }

  if (idx >= bytes.length) return undefined;
  const imgSlice = bytes.slice(idx);
  if (imgSlice.length < 16) return undefined;
  const blob = new Blob([imgSlice], { type: mime.includes('png') ? 'image/png' : 'image/jpeg' });
  return URL.createObjectURL(blob);
}

/**
 * Extracts real ID3v2 tags (TIT2, TPE1, TALB, APIC embedded cover art, USLT lyrics)
 * directly from local audio files in the browser without external servers.
 */
export async function parseAudioMetadata(file: File): Promise<ParsedAudioMeta> {
  const result: ParsedAudioMeta = {};
  try {
    const headSlice = await file.slice(0, 1024 * 1024).arrayBuffer();
    const bytes = new Uint8Array(headSlice);
    if (bytes.length < 10 || bytes[0] !== 0x49 || bytes[1] !== 0x44 || bytes[2] !== 0x33) {
      return result;
    }

    const version = bytes[3];
    const tagSize =
      ((bytes[6] & 0x7f) << 21) |
      ((bytes[7] & 0x7f) << 14) |
      ((bytes[8] & 0x7f) << 7) |
      (bytes[9] & 0x7f);

    let offset = 10;
    const flags = bytes[5];
    if ((flags & 0x40) !== 0 && version >= 3 && offset + 4 <= bytes.length) {
      const extSize =
        version === 4
          ? ((bytes[offset] & 0x7f) << 21) |
            ((bytes[offset + 1] & 0x7f) << 14) |
            ((bytes[offset + 2] & 0x7f) << 7) |
            (bytes[offset + 3] & 0x7f)
          : (bytes[offset] << 24) |
            (bytes[offset + 1] << 16) |
            (bytes[offset + 2] << 8) |
            bytes[offset + 3];
      offset += Math.max(4, extSize);
    }

    const limit = Math.min(bytes.length, 10 + tagSize);

    while (offset < limit) {
      if (bytes[offset] === 0) break;

      if (version === 2) {
        if (offset + 6 > limit) break;
        const id = String.fromCharCode(bytes[offset], bytes[offset + 1], bytes[offset + 2]);
        const size = (bytes[offset + 3] << 16) | (bytes[offset + 4] << 8) | bytes[offset + 5];
        offset += 6;
        if (size <= 0 || offset + size > limit) break;
        const payload = bytes.slice(offset, offset + size);
        if (id === 'TT2') result.title = decodeTextFrame(payload);
        else if (id === 'TP1') result.artist = decodeTextFrame(payload);
        else if (id === 'TAL') result.album = decodeTextFrame(payload);
        else if (id === 'PIC' && !result.coverUrl) result.coverUrl = parseApicFrame(payload, true);
        offset += size;
      } else {
        if (offset + 10 > limit) break;
        const id = String.fromCharCode(
          bytes[offset],
          bytes[offset + 1],
          bytes[offset + 2],
          bytes[offset + 3]
        );
        const size =
          version === 4
            ? ((bytes[offset + 4] & 0x7f) << 21) |
              ((bytes[offset + 5] & 0x7f) << 14) |
              ((bytes[offset + 6] & 0x7f) << 7) |
              (bytes[offset + 7] & 0x7f)
            : ((bytes[offset + 4] & 0xff) << 24) |
              ((bytes[offset + 5] & 0xff) << 16) |
              ((bytes[offset + 6] & 0xff) << 8) |
              (bytes[offset + 7] & 0xff);
        offset += 10;
        if (size <= 0 || offset + size > limit) break;
        const payload = bytes.slice(offset, offset + size);

        if (id === 'TIT2') result.title = decodeTextFrame(payload);
        else if (id === 'TPE1') result.artist = decodeTextFrame(payload);
        else if (id === 'TALB') result.album = decodeTextFrame(payload);
        else if (id === 'APIC' && !result.coverUrl) {
          result.coverUrl = parseApicFrame(payload, false);
        } else if (id === 'USLT' && payload.length > 4) {
          // Skip encoding + 3-byte language + descriptor null terminator
          let pIdx = 4;
          const enc = payload[0];
          if (enc === 1 || enc === 2) {
            while (pIdx + 1 < payload.length && !(payload[pIdx] === 0 && payload[pIdx + 1] === 0)) {
              pIdx += 2;
            }
            pIdx += 2;
          } else {
            while (pIdx < payload.length && payload[pIdx] !== 0) pIdx++;
            pIdx += 1;
          }
          const rawLyrics = decodeTextFrame(new Uint8Array([enc, ...payload.slice(pIdx)]));
          if (rawLyrics) {
            const parsedLrc = parseLrcContent(rawLyrics);
            result.lyrics =
              parsedLrc.length > 0
                ? parsedLrc
                : rawLyrics
                    .split(/\r?\n/)
                    .filter((l) => l.trim().length > 0)
                    .map((l, i) => ({ timeSec: i * 4, text: l.trim() }));
          }
        }
        offset += size;
      }
    }
  } catch {
    // Gracefully fallback to filename metadata
  }
  return result;
}

/**
 * Compresses an uploaded background image into a resized JPEG Data URL
 * so it persists reliably in localStorage across restarts.
 */
export function compressImageFileToDataUrl(file: File, maxDim = 1600): Promise<string> {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onerror = () => reject(new Error('No se pudo leer la imagen.'));
    reader.onload = () => {
      const img = new Image();
      img.onerror = () => reject(new Error('Imagen no compatible.'));
      img.onload = () => {
        const scale = Math.min(1, maxDim / Math.max(img.width, img.height));
        const w = Math.max(1, Math.round(img.width * scale));
        const h = Math.max(1, Math.round(img.height * scale));
        const canvas = document.createElement('canvas');
        canvas.width = w;
        canvas.height = h;
        const ctx = canvas.getContext('2d');
        if (!ctx) {
          resolve(String(reader.result));
          return;
        }
        ctx.drawImage(img, 0, 0, w, h);
        resolve(canvas.toDataURL('image/jpeg', 0.84));
      };
      img.src = String(reader.result);
    };
    reader.readAsDataURL(file);
  });
}

/**
 * Samples dominant ambient colors from an artwork URL to drive dynamic player glow.
 */
export function extractAmbientColorsFromImage(
  imageUrl: string
): Promise<{ primary: string; secondary: string } | null> {
  return new Promise((resolve) => {
    if (!imageUrl) {
      resolve(null);
      return;
    }
    const img = new Image();
    img.crossOrigin = 'anonymous';
    img.onload = () => {
      try {
        const canvas = document.createElement('canvas');
        canvas.width = 16;
        canvas.height = 16;
        const ctx = canvas.getContext('2d');
        if (!ctx) {
          resolve(null);
          return;
        }
        ctx.drawImage(img, 0, 0, 16, 16);
        const data = ctx.getImageData(0, 0, 16, 16).data;
        let r1 = 0,
          g1 = 0,
          b1 = 0,
          c1 = 0;
        let r2 = 0,
          g2 = 0,
          b2 = 0,
          c2 = 0;
        for (let i = 0; i < data.length; i += 4) {
          const r = data[i];
          const g = data[i + 1];
          const b = data[i + 2];
          if (i < data.length / 2) {
            r1 += r;
            g1 += g;
            b1 += b;
            c1++;
          } else {
            r2 += r;
            g2 += g;
            b2 += b;
            c2++;
          }
        }
        if (c1 === 0 || c2 === 0) {
          resolve(null);
          return;
        }
        resolve({
          primary: `rgb(${Math.round(r1 / c1)}, ${Math.round(g1 / c1)}, ${Math.round(b1 / c1)})`,
          secondary: `rgb(${Math.round(r2 / c2)}, ${Math.round(g2 / c2)}, ${Math.round(b2 / c2)})`,
        });
      } catch {
        resolve(null);
      }
    };
    img.onerror = () => resolve(null);
    img.src = imageUrl;
  });
}
