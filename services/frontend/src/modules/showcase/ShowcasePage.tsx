import { memo, useCallback, useEffect, useRef, useState, type Dispatch, type RefObject, type SetStateAction } from "react";
import { Link } from "react-router-dom";
import { useAuthStore, useIsAuthenticated } from "../../shared/authStore";
import { ROLE_HOME } from "../../shared/roles";
import "./redHatMonoFont.css";
import styles from "./ShowcasePage.module.css";
import {
  FPS,
  G0,
  MAX_STATE,
  SHOWCASE_ASSETS,
  SHOWCASE_TEXT,
  STATES,
  STATEMENT_IMG,
  STEP_GAP_MS,
  framesForTransition,
  rectsFor,
  textProgress,
  toPixelRect,
  type LayoutMetrics,
  type Rect,
  type ShowcaseImageSpec,
  type TextKey,
  type TileId,
} from "./showcaseSpec";

type FitEntry = {
  box: HTMLDivElement;
  im: HTMLImageElement;
  x: number;
  y: number;
  w: number;
  h: number;
  W: number;
  H: number;
  px: number;
  py: number;
  rot: boolean;
  base: number;
};

type StageProps = {
  portalPath: string;
  portalLabel: string;
  onOpenMenu: () => void;
  menuOpenRef: RefObject<boolean>;
  stepRef: RefObject<((dir: 1 | -1) => void) | null>;
  onStateChange: Dispatch<SetStateAction<number>>;
};

const TEXT_KEYS: readonly TextKey[] = ["card1", "stmt", "card2", "c2bodyFade", "num", "c3body", "para"];

function TileImage({ spec }: { spec: ShowcaseImageSpec }) {
  return (
    <div className={spec.isCut ? `${styles.fit} ${styles.cut}` : styles.fit}>
      <img src={spec.src} alt={spec.alt} data-crop={spec.crop} data-pos={spec.pos} />
    </div>
  );
}

/**
 * Memoized stage keeps imperative animation transforms and typing carets isolated
 * from React drawer/slide indicator state updates.
 */
const ShowcaseStage = memo(function ShowcaseStage({
  portalPath,
  portalLabel,
  onOpenMenu,
  menuOpenRef,
  stepRef,
  onStateChange,
}: StageProps) {
  const rootRef = useRef<HTMLDivElement | null>(null);
  const cardRef = useRef<HTMLElement | null>(null);
  const gridRef = useRef<HTMLDivElement | null>(null);
  const clipRef = useRef<HTMLDivElement | null>(null);
  const [ready, setReady] = useState(false);

  useEffect(() => {
    const rootEl = rootRef.current;
    const cardEl = cardRef.current;
    const gridEl = gridRef.current;
    const clipEl = clipRef.current;
    if (!rootEl || !cardEl || !gridEl || !clipEl) return;

    const prevTitle = document.title;
    document.title = "SONU. Studio";

    const rm = window.matchMedia("(prefers-reduced-motion: reduce)");
    let disposed = false;
    let rafId: number | null = null;
    const timers = new Set<number>();

    const scheduleTimer = (fn: () => void, ms: number): number => {
      const id = window.setTimeout(() => {
        timers.delete(id);
        if (!disposed) fn();
      }, ms);
      timers.add(id);
      return id;
    };

    const els: Partial<Record<TileId, HTMLElement>> = {};
    const tileIds: TileId[] = [];
    clipEl.querySelectorAll<HTMLElement>("[data-el]").forEach((node) => {
      const key = node.dataset.el as TileId | undefined;
      if (!key) return;
      els[key] = node;
      tileIds.push(key);
    });

    const fitMap = new Map<TileId, FitEntry[]>();
    for (const id of tileIds) {
      const tileNode = els[id];
      if (!tileNode) continue;
      const entries: FitEntry[] = [];
      tileNode.querySelectorAll<HTMLImageElement>("img[data-crop]").forEach((im) => {
        const box = im.parentElement as HTMLDivElement | null;
        if (!box) return;
        const [x, y, w, h, W, H] = (im.dataset.crop || "").split(",").map(Number);
        const [px, py] = (im.dataset.pos || ".5,.5").split(",").map(Number);
        entries.push({ box, im, x, y, w, h, W, H, px, py, rot: id === "wave", base: 1 });
      });
      fitMap.set(id, entries);
    }

    const texts: Partial<Record<TextKey, HTMLElement>> = {};
    clipEl.querySelectorAll<HTMLElement>("[data-type]").forEach((node) => {
      const key = node.dataset.type as TextKey | undefined;
      if (key) {
        texts[key] = node;
        node.textContent = "";
      }
    });

    const c2body = clipEl.querySelector<HTMLElement>(`.${styles.c2} .${styles.body}`);
    const paraEl = texts.para;
    const stmtEl = texts.stmt;

    const visMap = new Map<TileId, number>();
    const sigMap = new Map<TextKey, string>();

    let layout: LayoutMetrics = { cw: 0, ch: 0, gx: 0, gy: 0, gw: 0, gh: 0, sx: 1, sy: 1 };
    let phone = false;
    let stmtText: string = SHOWCASE_TEXT.stmt;
    let adv = 0.6;

    const layoutFits = () => {
      for (const id of tileIds) {
        const rs = STATES.filter((st) => Boolean(st[id])).map((st) =>
          toPixelRect(st[id] as Rect, layout, phone),
        );
        const entries = fitMap.get(id) || [];
        for (const c of entries) {
          const rot = c.rot && phone;
          const w = rot ? c.h : c.w;
          const h = rot ? c.w : c.h;
          c.base = Math.max(0.05, ...rs.map((r) => Math.max(r.w / w, r.h / h)));
          c.box.style.width = `${c.w * c.base}px`;
          c.box.style.height = `${c.h * c.base}px`;
          c.im.style.width = `${c.W * c.base}px`;
          c.im.style.height = `${c.H * c.base}px`;
          c.im.style.left = `${-c.x * c.base}px`;
          c.im.style.top = `${-c.y * c.base}px`;
        }
      }
    };

    const fitCrop = (c: FitEntry, r: Rect) => {
      if (c.rot && phone) {
        const s = Math.max(r.w / c.h, r.h / c.w);
        const ox = (r.w - c.h * s) * 0.5;
        const oy = (r.h - c.w * s) * 0.5;
        c.box.style.transform = `translate3d(${ox + c.h * s}px,${oy}px,0) rotate(90deg) scale(${s / c.base})`;
        return;
      }
      const s = Math.max(r.w / c.w, r.h / c.h);
      c.box.style.transform = `translate3d(${(r.w - c.w * s) * c.px}px,${(r.h - c.h * s) * c.py}px,0) scale(${s / c.base})`;
    };

    const measure = () => {
      const cb = clipEl.getBoundingClientRect();
      const gb = gridEl.getBoundingClientRect();
      phone = window.matchMedia("(max-width:700px) and (orientation:portrait)").matches;
      const nextStmt = phone ? "Every sound is \nour identity" : "Every sound is our identity";
      if (stmtText !== nextStmt) {
        stmtText = nextStmt;
        sigMap.delete("stmt");
      }
      layout = {
        cw: cb.width,
        ch: cb.height,
        gx: gb.left - cb.left,
        gy: gb.top - cb.top,
        gw: gb.width,
        gh: gb.height,
        sx: gb.width / G0.w,
        sy: gb.height / G0.h,
      };
      layoutFits();
    };

    const measureAdv = () => {
      const ctx = document.createElement("canvas").getContext("2d");
      if (!ctx) return;
      ctx.font = '300 100px "Red Hat Mono"';
      const measured = ctx.measureText(SHOWCASE_TEXT.stmt).width;
      if (measured > 0) {
        adv = measured / SHOWCASE_TEXT.stmt.length / 100;
      }
    };

    const placeStatement = (r: Rect) => {
      if (!stmtEl) return;
      const s = Math.max(r.w / STATEMENT_IMG.w, r.h / STATEMENT_IMG.h);
      const ox = (r.w - STATEMENT_IMG.w * s) * STATEMENT_IMG.posX;
      const edge = ox + STATEMENT_IMG.hx * s;
      const lines = stmtText.split("\n");
      const last = lines[lines.length - 1].length;
      const longest = Math.max(...lines.map((l) => l.length));
      const fs = Math.max(
        12,
        Math.min(
          layout.gh * (phone ? 0.06 : 0.095),
          (edge - layout.gw * 0.04) / ((longest - (longest === last ? 1 : 0)) * adv),
        ),
      );
      const w = longest * adv * fs;
      const lh = fs * 1.05;
      stmtEl.style.transform = `translate3d(${edge + adv * fs * 0.5 - w}px,${r.h * 0.45 - lh * (lines.length - 0.5)}px,0) scale(${fs / 100})`;
    };

    const placePara = () => {
      if (!paraEl) return;
      const r = { x: layout.gx, y: layout.gy };
      if (phone) {
        paraEl.style.width = `${layout.gw * 0.56}px`;
        paraEl.style.transform = `translate3d(${r.x + layout.gw * 0.02}px,${r.y + layout.gh * 0.02}px,0)`;
      } else {
        paraEl.style.width = `${layout.gw * 0.6}px`;
        paraEl.style.transform = `translate3d(${r.x}px,${r.y + layout.gh * 0.068}px,0)`;
      }
    };

    const setText = (key: TextKey, p: number) => {
      if (key === "c2bodyFade") return;
      const node = texts[key];
      if (!node) return;
      const textVal = key === "stmt" ? stmtText : SHOWCASE_TEXT[key];
      const count = Math.round(p * textVal.length);
      const sig = `${count}${p > 0 && p < 1 ? "|" : ""}`;
      if (sigMap.get(key) === sig) return;
      sigMap.set(key, sig);
      node.textContent = textVal.slice(0, count);
      if (p > 0 && p < 1) {
        const caret = document.createElement("span");
        caret.className = styles.caret;
        node.appendChild(caret);
      }
    };

    const draw = (k: number, f: number) => {
      const rs = rectsFor(k, f, tileIds, layout, phone);
      for (const id of tileIds) {
        const node = els[id];
        if (!node) continue;
        const r = rs[id];
        if (!r || r.w < 1 || r.h < 0.5 || r.x > layout.cw || r.y > layout.ch || r.x + r.w < 0 || r.y + r.h < 0) {
          if (visMap.get(id) !== 0) {
            node.style.visibility = "hidden";
            visMap.set(id, 0);
          }
          continue;
        }
        if (visMap.get(id) !== 1) {
          node.style.visibility = "visible";
          visMap.set(id, 1);
        }
        node.style.transform = `translate3d(${r.x}px,${r.y}px,0)`;
        node.style.width = `${r.w}px`;
        node.style.height = `${r.h}px`;
        for (const c of fitMap.get(id) || []) fitCrop(c, r);
        if (id === "C") placeStatement(r);
      }

      for (const key of TEXT_KEYS) {
        setText(key, textProgress(key, k, f));
      }
      if (c2body) {
        c2body.style.opacity = String(textProgress("c2bodyFade", k, f));
      }
      const pp = textProgress("para", k, f);
      if (paraEl) {
        paraEl.style.visibility = pp > 0 ? "visible" : "hidden";
        if (pp > 0) placePara();
      }
    };

    let state = 0;
    let animating = false;
    let lastStep = -1e9;
    let queued: -1 | 0 | 1 = 0;
    let busy = false;

    const play = (k: number, dir: 1 | -1, done?: () => void) => {
      const n = framesForTransition(k);
      const dur = rm.matches ? 0 : (n / FPS) * 1000;
      const t0 = performance.now();
      animating = true;

      const step = (now: number) => {
        if (disposed) return;
        const p = dur ? Math.min(1, (now - t0) / dur) : 1;
        const f = (dir > 0 ? p : 1 - p) * n;
        draw(k, f);
        if (p < 1) {
          rafId = requestAnimationFrame(step);
        } else {
          animating = false;
          rafId = null;
          done?.();
        }
      };
      rafId = requestAnimationFrame(step);
    };

    const request = (dir: 1 | -1) => {
      if (state < 1) return;
      if (busy || performance.now() - lastStep < STEP_GAP_MS) {
        queued = dir;
        return;
      }
      go(dir);
    };

    const go = (dir: 1 | -1) => {
      const target = state + dir;
      if (target < 1 || target > MAX_STATE) {
        queued = 0;
        return;
      }
      busy = true;
      lastStep = performance.now();
      const k = dir > 0 ? target : state;
      play(k, dir, () => {
        state = target;
        onStateChange(target);
        const wait = Math.max(0, STEP_GAP_MS - (performance.now() - lastStep));
        scheduleTimer(() => {
          busy = false;
          if (queued) {
            const q = queued;
            queued = 0;
            request(q);
          }
        }, wait);
      });
    };

    stepRef.current = request;

    const redraw = () => {
      measure();
      if (animating) return;
      const activeK = Math.max(1, state);
      draw(activeK, state === 0 ? 0 : framesForTransition(activeK));
    };

    let wLast = 0;
    let wArmed = true;
    let wAvg = 0;
    let wPrev = 0;
    let wReq = -1e9;

    const onWheel = (e: WheelEvent) => {
      if (menuOpenRef.current) return;
      e.preventDefault();
      const now = performance.now();
      let d = e.deltaY;
      if (e.deltaMode === 1) d *= 16;
      else if (e.deltaMode === 2) d *= window.innerHeight;
      const a = Math.abs(d);
      if (!a) return;
      const dir: 1 | -1 = d > 0 ? 1 : -1;
      const newRun = now - wLast > 180;
      if (newRun) {
        wArmed = true;
        wAvg = a;
      } else if (a < wPrev) {
        wArmed = true;
      }
      if (wArmed && (newRun || (a > wAvg * 1.35 && a > wPrev * 1.1))) {
        request(dir);
        wArmed = false;
        wReq = now;
      } else if (!newRun && a >= 8 && a >= wAvg * 0.95 && a >= wPrev * 0.95 && now - wReq >= STEP_GAP_MS - 50) {
        request(dir);
        wReq = now;
      }
      wAvg = wAvg * 0.8 + a * 0.2;
      wPrev = a;
      wLast = now;
    };

    let ty: number | null = null;
    const onTouchStart = (e: TouchEvent) => {
      if (menuOpenRef.current) return;
      ty = e.touches[0].clientY;
    };
    const onTouchMove = (e: TouchEvent) => {
      if (menuOpenRef.current || ty === null) return;
      const dy = ty - e.touches[0].clientY;
      if (Math.abs(dy) > 40) {
        request(dy > 0 ? 1 : -1);
        ty = null;
      }
    };
    const onTouchEnd = () => {
      ty = null;
    };

    const onKeyDown = (e: KeyboardEvent) => {
      if (menuOpenRef.current) return;
      if (["ArrowDown", "PageDown", " ", "Spacebar"].includes(e.key)) {
        e.preventDefault();
        request(1);
      } else if (["ArrowUp", "PageUp"].includes(e.key)) {
        e.preventDefault();
        request(-1);
      }
    };

    rootEl.addEventListener("wheel", onWheel, { passive: false });
    rootEl.addEventListener("touchstart", onTouchStart, { passive: true });
    rootEl.addEventListener("touchmove", onTouchMove, { passive: true });
    rootEl.addEventListener("touchend", onTouchEnd, { passive: true });
    window.addEventListener("keydown", onKeyDown);
    window.addEventListener("resize", redraw);

    measure();
    draw(1, 0);

    let started = false;
    const start = () => {
      if (disposed || started) return;
      started = true;
      setReady(true);
      if (!rm.matches) {
        cardEl.querySelectorAll<HTMLElement>(`.${styles.reveal}`).forEach((node, i) => {
          if (typeof node.animate === "function") {
            node.animate(
              [{ opacity: 0, transform: "translateY(14px)" }, { opacity: 1, transform: "none" }],
              { duration: 900, delay: 60 * i, easing: "cubic-bezier(.22,1,.36,1)", fill: "backwards" },
            );
          }
        });
      }
      scheduleTimer(() => {
        busy = true;
        lastStep = performance.now();
        play(1, 1, () => {
          state = 1;
          onStateChange(1);
          scheduleTimer(() => {
            busy = false;
            if (queued) {
              const q = queued;
              queued = 0;
              request(q);
            }
          }, 200);
        });
      }, rm.matches ? 0 : 660);
    };

    const imgs = [...clipEl.querySelectorAll<HTMLImageElement>(`.${styles.tile} img`)];
    Promise.all([
      document.fonts ? document.fonts.ready : Promise.resolve(),
      ...imgs.map((im) => (im.decode ? im.decode().catch(() => undefined) : Promise.resolve())),
    ]).then(() => {
      if (disposed) return;
      measureAdv();
      start();
    });

    scheduleTimer(start, 2500);

    return () => {
      disposed = true;
      stepRef.current = null;
      if (rafId !== null) cancelAnimationFrame(rafId);
      for (const id of timers) window.clearTimeout(id);
      timers.clear();
      rootEl.removeEventListener("wheel", onWheel);
      rootEl.removeEventListener("touchstart", onTouchStart);
      rootEl.removeEventListener("touchmove", onTouchMove);
      rootEl.removeEventListener("touchend", onTouchEnd);
      window.removeEventListener("keydown", onKeyDown);
      window.removeEventListener("resize", redraw);
      document.title = prevTitle;
    };
  }, [menuOpenRef, onStateChange, stepRef]);

  return (
    <div ref={rootRef} className={`${styles.root} ${styles.js} ${ready ? styles.ready : ""}`}>
      <main ref={cardRef} className={styles.card} aria-label="SONU. sound object studio">
        <nav className={styles.nav}>
          <Link className={`${styles.brand} ${styles.reveal}`} to="/showcase" aria-label="SONU. home">
            SONU.
          </Link>
          <div className={styles.navRight}>
            <div className={`${styles.socials} ${styles.reveal}`}>
              <a href="#social-one" onClick={(e) => e.preventDefault()} aria-label="Social link one">
                <svg viewBox="0 0 24 24">
                  <path d="M14 8h3V4h-3a4 4 0 0 0-4 4v3H7v4h3v6h4v-6h3l1-4h-4V8z" />
                </svg>
              </a>
              <a href="#social-two" onClick={(e) => e.preventDefault()} aria-label="Social link two">
                <svg viewBox="0 0 24 24">
                  <rect x="4" y="4" width="16" height="16" rx="5" />
                  <circle cx="12" cy="12" r="3.6" />
                  <circle cx="17" cy="7" r=".6" />
                </svg>
              </a>
              <a href="#social-three" onClick={(e) => e.preventDefault()} aria-label="Social link three">
                <svg viewBox="0 0 24 24">
                  <rect x="3" y="6" width="18" height="12" rx="4" />
                  <path d="M10.5 9.5v5l4-2.5z" />
                </svg>
              </a>
            </div>
            <a className={`${styles.mail} ${styles.reveal}`} href="mailto:hello@sonustudio.design">
              hello@sonustudio.design
            </a>
            <button
              className={`${styles.menu} ${styles.reveal}`}
              type="button"
              onClick={onOpenMenu}
              aria-haspopup="dialog"
            >
              <i aria-hidden="true">
                <b />
                <b />
                <b />
                <b />
              </i>
              Menu
            </button>
          </div>
        </nav>

        <h1 className={`${styles.title} ${styles.reveal}`}>Studio</h1>
        <div ref={gridRef} className={styles.grid} aria-hidden="true" />

        <div ref={clipRef} className={styles.clip}>
          <div className={styles.tile} data-el="A">
            <TileImage spec={SHOWCASE_ASSETS.A} />
          </div>
          <div className={styles.tile} data-el="B">
            <TileImage spec={SHOWCASE_ASSETS.B} />
          </div>
          <div className={styles.tile} data-el="D">
            <TileImage spec={SHOWCASE_ASSETS.D} />
          </div>
          <div className={`${styles.tile} ${styles.acc} ${styles.c1}`} data-el="card1">
            <p className={styles.tText} data-type="card1" />
            <span className={styles.arrow} aria-hidden="true">
              <svg viewBox="0 0 24 24">
                <path d="M7 17 17 7M9 7h8v8" />
              </svg>
            </span>
          </div>
          <div className={styles.tile} data-el="C">
            <TileImage spec={SHOWCASE_ASSETS.C_BG} />
            <p className={`${styles.stmt} ${styles.tText}`} data-type="stmt" />
            <TileImage spec={SHOWCASE_ASSETS.C_CUT} />
          </div>
          <div className={styles.tile} data-el="E">
            <TileImage spec={SHOWCASE_ASSETS.E} />
          </div>
          <div className={`${styles.tile} ${styles.acc} ${styles.c2}`} data-el="card2">
            <p className={styles.tText} data-type="card2" />
            <p className={styles.body}>Tested in our own listening room.</p>
          </div>
          <div className={styles.tile} data-el="F">
            <TileImage spec={SHOWCASE_ASSETS.F} />
          </div>
          <div className={`${styles.tile} ${styles.acc} ${styles.c3}`} data-el="card3">
            <p className={`${styles.num} ${styles.tText}`} data-type="num" />
            <p className={`${styles.tText} ${styles.b}`} data-type="c3body" />
          </div>
          <div className={styles.tile} data-el="G">
            <TileImage spec={SHOWCASE_ASSETS.G} />
          </div>
          <div className={styles.tile} data-el="wave" style={{ background: "var(--card)" }}>
            <TileImage spec={SHOWCASE_ASSETS.wave} />
          </div>
          <div className={styles.tile} data-el="portrait">
            <TileImage spec={SHOWCASE_ASSETS.portrait} />
          </div>
          <p className={`${styles.para} ${styles.tText}`} data-type="para" />
        </div>

        <p className={`${styles.footCopy} ${styles.reveal}`}>
          We build expressive sound objects.
          <br />
          From concept to form, we design for listening.
        </p>
        <Link className={`${styles.more} ${styles.reveal}`} to={portalPath}>
          {portalLabel}
          <i aria-hidden="true">
            <svg viewBox="0 0 24 24">
              <path d="M5 12h14M13 6l6 6-6 6" />
            </svg>
          </i>
        </Link>
      </main>
    </div>
  );
});

export default function ShowcasePage() {
  const authed = useIsAuthenticated();
  const role = useAuthStore((s) => s.role);
  const portalPath = authed && role ? ROLE_HOME[role] : "/login";
  const portalLabel = authed && role ? "Portal" : "Get more";

  const [menuOpen, setMenuOpen] = useState(false);
  const [currentSlide, setCurrentSlide] = useState(1);

  const menuOpenRef = useRef(false);
  const stepRef = useRef<((dir: 1 | -1) => void) | null>(null);

  useEffect(() => {
    menuOpenRef.current = menuOpen;
  }, [menuOpen]);

  const openMenu = useCallback(() => setMenuOpen(true), []);
  const closeMenu = useCallback(() => setMenuOpen(false), []);

  useEffect(() => {
    if (!menuOpen) return;
    const onEscape = (e: KeyboardEvent) => {
      if (e.key === "Escape") setMenuOpen(false);
    };
    window.addEventListener("keydown", onEscape);
    return () => window.removeEventListener("keydown", onEscape);
  }, [menuOpen]);

  return (
    <>
      <ShowcaseStage
        portalPath={portalPath}
        portalLabel={portalLabel}
        onOpenMenu={openMenu}
        menuOpenRef={menuOpenRef}
        stepRef={stepRef}
        onStateChange={setCurrentSlide}
      />

      {menuOpen && (
        <div className={styles.root} style={{ background: "transparent", zIndex: 20 }}>
          <div
            className={styles.drawerBackdrop}
            role="dialog"
            aria-modal="true"
            aria-label="Showcase navigation menu"
            onClick={closeMenu}
          >
            <aside className={styles.drawer} onClick={(e) => e.stopPropagation()}>
              <div>
                <div className={styles.drawerHead}>
                  <span className={styles.drawerBrand}>SONU.</span>
                  <button className={styles.drawerClose} type="button" onClick={closeMenu}>
                    Close
                  </button>
                </div>

                <div className={styles.drawerLinks} style={{ marginTop: 28 }}>
                  <Link className={styles.drawerCta} to={portalPath} onClick={closeMenu}>
                    <span>{authed && role ? "Open Dashboard" : "Sign In to Portal"}</span>
                    <span>-&gt;</span>
                  </Link>
                  <a className={styles.drawerSecondary} href="mailto:hello@sonustudio.design">
                    <span>hello@sonustudio.design</span>
                  </a>
                </div>
              </div>

              <div className={styles.drawerSteps}>
                <span className={styles.drawerStepLabel}>
                  Reel Frame {String(currentSlide).padStart(2, "0")} / {String(MAX_STATE).padStart(2, "0")}
                </span>
                <div className={styles.drawerStepRow}>
                  <button
                    className={styles.drawerStepBtn}
                    type="button"
                    disabled={currentSlide <= 1}
                    onClick={() => stepRef.current?.(-1)}
                  >
                    Previous
                  </button>
                  <button
                    className={styles.drawerStepBtn}
                    type="button"
                    disabled={currentSlide >= MAX_STATE}
                    onClick={() => stepRef.current?.(1)}
                  >
                    Next
                  </button>
                </div>
              </div>
            </aside>
          </div>
        </div>
      )}
    </>
  );
}
