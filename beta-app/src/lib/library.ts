// Reads the same live files as the website and the apps:
// /assets/app/materials.json (every file) and /assets/app/search-help.json (Arabic/English words).

export type Item = { u: string; t: string; s: string; p: string; c: string; tag?: string; d?: string };
type Subject = { p: string; t: string; ar?: string; c: string; e?: string; n: number };
type Term = { en: string; ar: string; alt?: string[] };
export type Hit = Item & { e: string; score: number };
export type Library = { items: (Item & { key: string })[]; emoji: Record<string, string>; stop: Set<string>; groups: Map<string, string[]> };

// Shown in the input's "model" menu: where to search.
export const SCOPES = ["All subjects", "Engineering & IT", "Medical & health", "Business & maths", "Arts & languages", "Popular & general", "Other faculties"];
const SCOPE_CATEGORY: Record<string, string> = {
  "Engineering & IT": "Engineering & IT",
  "Medical & health": "Medical & health sciences",
  "Business & maths": "Business, maths & statistics",
  "Arts & languages": "Arts, languages & Shariah",
  "Popular & general": "Popular & general",
  "Other faculties": "Other faculties",
};

// Shown in the input's "effort" button: how strict the match is.
export const MODES = ["Exact", "Smart", "Wide"];

export function normalize(s: string): string {
  return s
    .toLowerCase()
    .replace(/[ً-ْـ]/g, "") // harakat, tatweel
    .replace(/[أإآ]/g, "ا")
    .replace(/ة/g, "ه")
    .replace(/ى/g, "ي")
    .replace(/[٠-٩]/g, (d) => String("٠١٢٣٤٥٦٧٨٩".indexOf(d)))
    .replace(/[^\p{L}\p{N}]+/gu, " ")
    .trim();
}

export async function loadLibrary(): Promise<Library> {
  const [mat, help] = await Promise.all([
    fetch("/assets/app/materials.json", { cache: "no-cache" }).then((r) => r.json()),
    fetch("/assets/app/search-help.json", { cache: "no-cache" }).then((r) => r.json()).catch(() => ({ stop: [], terms: [] })),
  ]);
  const subjects: Subject[] = mat.subjects || [];
  const emoji: Record<string, string> = {};
  const subjectAr: Record<string, string> = {};
  for (const s of subjects) {
    emoji[s.t] = s.e || "📄";
    if (s.ar) subjectAr[s.t] = s.ar;
  }
  const items = (mat.items as Item[]).map((it) => ({
    ...it,
    key: " " + normalize(`${it.t} ${it.s} ${subjectAr[it.s] || ""} ${it.tag || ""}`) + " ",
  }));
  const groups = new Map<string, string[]>();
  for (const term of (help.terms || []) as Term[]) {
    const words = [term.en, term.ar, ...(term.alt || [])].map(normalize).filter(Boolean);
    for (const w of words) groups.set(w, words);
  }
  return { items, emoji, stop: new Set(((help.stop || []) as string[]).map(normalize)), groups };
}

export function search(lib: Library, query: string, scope: string, mode: string): { hits: Hit[]; total: number } {
  const words = normalize(query).split(" ").filter((w) => w && !lib.stop.has(w));
  if (!words.length) return { hits: [], total: 0 };
  const category = SCOPE_CATEGORY[scope];
  const smart = mode !== "Exact";
  const wide = mode === "Wide";
  // Each word becomes a list of spellings (the word itself + its Arabic/English partners from search-help.json).
  const alts = words.map((w) => (smart ? lib.groups.get(w) || [w] : [w]));

  const scored: Hit[] = [];
  for (const it of lib.items) {
    if (category && it.c !== category) continue;
    let score = 0;
    let matched = 0;
    for (let i = 0; i < alts.length; i++) {
      let best = 0;
      for (const a of alts[i]) {
        if (it.key.includes(" " + a + " ")) best = Math.max(best, a === words[i] ? 3 : 2.5);
        else if (it.key.includes(" " + a)) best = Math.max(best, a === words[i] ? 2 : 1.5);
        else if (a.length > 2 && it.key.includes(a)) best = Math.max(best, 1);
      }
      if (best) {
        matched++;
        score += best;
      }
    }
    if (!matched || (!wide && matched < words.length)) continue;
    if (it.d) score += 0.3; // dated items are the newer uploads
    scored.push({ ...it, e: lib.emoji[it.s] || "📄", score: score + matched * 2 });
  }
  scored.sort((a, b) => b.score - a.score || (b.d || "").localeCompare(a.d || ""));
  return { hits: scored.slice(0, 40), total: scored.length };
}
