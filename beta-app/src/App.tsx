import { useEffect, useMemo, useState } from "react";
import { ArrowLeft, ExternalLink, FlaskConical, Home, Loader2, MessageCircle, MessageSquareWarning, Newspaper, Search, Upload, User } from "lucide-react";
import { PromptInput } from "@/components/ui/ai-chat-input";
import { Dock } from "@/components/ui/dock-two";
import { ExpandingSearchDock } from "@/components/ui/expanding-search-dock-shadcnui";
import { loadLibrary, search, SCOPES, MODES, type Library, type Hit } from "@/lib/library";

type Turn = { q: string; scope: string; mode: string; hits: Hit[]; total: number };

const go = (path: string) => () => window.location.assign(path);
const DOCK = [
  { icon: Home, label: "Home", onClick: go("/") },
  { icon: Newspaper, label: "Feed", onClick: go("/feed/") },
  { icon: MessageCircle, label: "Chat", onClick: go("/chat/") },
  { icon: Upload, label: "Upload", onClick: go("/upload/uploadmethod") },
  { icon: User, label: "Profile", onClick: go("/account/") },
];

export default function App() {
  const [lib, setLib] = useState<Library | null>(null);
  const [error, setError] = useState(false);
  const [turns, setTurns] = useState<Turn[]>([]);

  useEffect(() => {
    loadLibrary().then(setLib).catch(() => setError(true));
  }, []);

  const count = useMemo(() => (lib ? lib.items.length.toLocaleString("en") : "…"), [lib]);

  const ask = (q: string, meta: { model: string; effort: string }) => {
    if (!lib) return;
    const { hits, total } = search(lib, q, meta.model, meta.effort);
    setTurns((t) => [{ q, scope: meta.model, mode: meta.effort, hits, total }, ...t].slice(0, 10));
  };

  return (
    <div
      className="relative min-h-screen w-full overflow-x-hidden"
      style={{
        backgroundImage:
          "radial-gradient(125% 125% at 50% 101%, rgba(245,87,2,1) 10.5%, rgba(245,120,2,1) 16%, rgba(245,140,2,1) 17.5%, rgba(245,170,100,1) 25%, rgba(238,174,202,1) 40%, rgba(202,179,214,1) 65%, rgba(148,201,233,1) 100%)",
        backgroundAttachment: "fixed",
      }}
    >
      <header className="mx-auto flex max-w-3xl items-center justify-between gap-3 px-4 pt-4">
        <a href="/" className="flex items-center gap-1.5 rounded-full bg-card/80 px-3 py-1.5 text-xs font-semibold text-foreground/80 shadow-sm backdrop-blur hover:bg-card">
          <ArrowLeft className="size-3.5" /> asubank.org
        </a>
        <div className="flex items-center gap-2">
          <span className="flex items-center gap-1.5 rounded-full bg-primary px-3 py-1.5 text-xs font-bold text-primary-foreground shadow-sm">
            <FlaskConical className="size-3.5" /> BETA
          </span>
          <ExpandingSearchDock placeholder="Search files..." onSearch={(q) => window.location.assign(`/guides/search?q=${encodeURIComponent(q)}`)} />
        </div>
      </header>

      <main className="mx-auto flex max-w-3xl flex-col items-center px-4 pb-32 pt-14">
        <h1 className="text-center text-3xl font-extrabold tracking-tight text-[#2a1a10] sm:text-4xl">
          Ask the UniHub library
        </h1>
        <p className="mt-2 text-center text-sm font-medium text-[#2a1a10]/75" dir="rtl">
          اسأل مكتبة UniHub: اكتب اسم المادة أو نوع الملف
        </p>
        <p className="mt-1 text-center text-xs text-[#2a1a10]/60">
          {error ? "Couldn't load the library. Check your connection and reload." : `${count} files · type in English or Arabic, or tap the mic`}
        </p>

        <div className="mt-8 flex w-full justify-center">
          <PromptInput
            onSubmit={(q, meta) => ask(q, meta)}
            placeholder={lib ? "Try: calculus midterm 2025" : "Loading the library…"}
            models={SCOPES}
            efforts={MODES}
            maxAttachments={0}
          />
        </div>

        {!lib && !error && <Loader2 className="mt-6 size-5 animate-spin text-[#2a1a10]/60" />}

        <div className="mt-10 flex w-full flex-col gap-6">
          {turns.map((t, i) => (
            <section key={turns.length - i} className="animate-in fade-in slide-in-from-bottom-2 rounded-3xl border border-border bg-card/95 p-4 shadow-lg backdrop-blur">
              <div className="mb-3 flex flex-wrap items-center gap-2 text-xs text-muted-foreground">
                <Search className="size-3.5" />
                <span className="font-semibold text-foreground" dir="auto">{t.q}</span>
                <span className="rounded-full bg-muted px-2 py-0.5">{t.scope}</span>
                <span className="rounded-full bg-muted px-2 py-0.5">{t.mode}</span>
                <span className="ml-auto">{t.total ? `${t.total} found${t.total > t.hits.length ? `, top ${t.hits.length}` : ""}` : "nothing found"}</span>
              </div>
              {t.hits.length === 0 ? (
                <p className="px-1 py-2 text-sm text-muted-foreground">
                  No files match. Try fewer words, the course number, or switch to <b>Wide</b>.{" "}
                  <a className="font-semibold text-primary underline" href="/upload/uploadmethod.html">Request or upload a file</a>
                </p>
              ) : (
                <ul className="flex flex-col divide-y divide-border">
                  {t.hits.map((h) => (
                    <li key={h.u + h.t}>
                      <a href={h.u} target="_blank" rel="noopener" className="group flex items-start gap-3 rounded-xl px-1 py-2.5 hover:bg-accent/60">
                        <span className="mt-0.5 text-lg leading-none">{h.e}</span>
                        <span className="min-w-0 flex-1">
                          <span className="block text-sm font-medium leading-snug" dir="auto">{h.t}</span>
                          <span className="mt-0.5 block text-xs text-muted-foreground">
                            {h.s}{h.d ? ` · added ${h.d}` : ""}
                          </span>
                        </span>
                        <ExternalLink className="mt-1 size-3.5 shrink-0 text-muted-foreground opacity-0 transition group-hover:opacity-100" />
                      </a>
                    </li>
                  ))}
                </ul>
              )}
            </section>
          ))}
        </div>

        <div className="mt-12 max-w-md rounded-2xl bg-card/85 p-4 text-center text-xs text-muted-foreground shadow-sm backdrop-blur">
          <p className="font-semibold text-foreground">This is a beta test of the new UniHub search.</p>
          <p className="mt-1">
            It searches the same library as the main site, right on your device. Something wrong or missing?
          </p>
          <a href="/legal/report" className="mt-2 inline-flex items-center gap-1.5 font-semibold text-primary underline">
            <MessageSquareWarning className="size-3.5" /> Send feedback
          </a>
        </div>
      </main>
      <Dock items={DOCK} className="pointer-events-none fixed inset-x-0 bottom-2 z-20 h-20" />
    </div>
  );
}
