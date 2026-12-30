export type TileId =
  | "A"
  | "B"
  | "C"
  | "D"
  | "E"
  | "F"
  | "G"
  | "card1"
  | "card2"
  | "card3"
  | "wave"
  | "portrait";

export type Rect = { x: number; y: number; w: number; h: number };
export type Side = "top" | "bottom" | "left" | "right";
export type EasingName = "io" | "out" | "in" | "lin" | "t0" | "t4";
export type TextKey = "card1" | "stmt" | "card2" | "c2bodyFade" | "num" | "c3body" | "para";

type ShiftSpec = { dx?: number; dy?: number };
type EndpointSpec = Side | ShiftSpec | Rect | undefined;

export type Segment = {
  el: TileId;
  f0: number;
  f1: number;
  e: EasingName;
  from?: EndpointSpec;
  to?: EndpointSpec;
  after?: boolean;
  hold?: number;
  props?: Array<keyof Rect>;
};

export type TieRule = {
  el: TileId;
  to: TileId;
  side: Side;
  grow?: boolean;
  push?: boolean;
};

export type TextCue = { k: TextKey; f0: number; f1: number };

export type TransitionSpec = {
  seg: Segment[];
  tie?: TieRule[];
  text: TextCue[];
};

export type StateLayout = Partial<Record<TileId, Rect>> & { para?: number };

export type LayoutMetrics = {
  cw: number;
  ch: number;
  gx: number;
  gy: number;
  gw: number;
  gh: number;
  sx: number;
  sy: number;
};

export type ShowcaseImageSpec = {
  src: string;
  alt: string;
  crop: string;
  pos: string;
  isCut?: boolean;
};

export const FPS = 30;
export const STEP_GAP_MS = 1100;
export const MAX_STATE = 10;

/** Desktop reference frame for normalized grid coordinates. */
export const G0 = { x: 60, y: 192, w: 1320, h: 595 };

/** Head cutout alignment metadata for tile C statement tucking. */
export const STATEMENT_IMG = { w: 2688, h: 1152, hx: 1915, posX: 0.75 };

export const SHOWCASE_TEXT = {
  card1: "We shape\nthe sound\nof things",
  stmt: "Every sound is our identity",
  card2: "We tune each\npart by ear",
  num: "+12k",
  c3body: "Listening is at the heart of every object we shape",
  para: "At our studio, we design sound objects that feel as good as they sound. Every piece starts with listening.",
} as const;

export const TEXT_STATE: Record<TextKey, number> = {
  card1: 2,
  stmt: 4,
  card2: 6,
  c2bodyFade: 6,
  num: 7,
  c3body: 7,
  para: 9,
};

export const SHOWCASE_ASSETS: Record<
  "A" | "B" | "D" | "C_BG" | "C_CUT" | "E" | "F" | "G" | "wave" | "portrait",
  ShowcaseImageSpec
> = {
  A: {
    src: "https://images.higgs.ai/?default=1&output=webp&url=https%3A%2F%2Fd8j0ntlcm91z4.cloudfront.net%2Fuser_38xzZboKViGWJOttwIXH07lWA1P%2Fhf_20261220_163431_3a4c3728-e111-4935-9aa6-99d89e023465.png&w=2048&q=85",
    alt: "Open-back headphones on a plinth",
    crop: "0,0,1024,1024,2048,2048",
    pos: ".5,.5",
  },
  B: {
    src: "https://images.higgs.ai/?default=1&output=webp&url=https%3A%2F%2Fd8j0ntlcm91z4.cloudfront.net%2Fuser_38xzZboKViGWJOttwIXH07lWA1P%2Fhf_20261220_163431_3a4c3728-e111-4935-9aa6-99d89e023465.png&w=2048&q=85",
    alt: "Walnut studio speaker",
    crop: "1024,0,1024,1024,2048,2048",
    pos: ".46,.5",
  },
  D: {
    src: "https://images.higgs.ai/?default=1&output=webp&url=https%3A%2F%2Fd8j0ntlcm91z4.cloudfront.net%2Fuser_38xzZboKViGWJOttwIXH07lWA1P%2Fhf_20261220_163437_1b76c638-5067-4e58-bdf7-e08ac66a73aa.png&w=2688&q=85",
    alt: "Analog synthesizer",
    crop: "560,175,1320,885,2688,1152",
    pos: ".48,.5",
  },
  C_BG: {
    src: "https://images.higgs.ai/?default=1&output=webp&url=https%3A%2F%2Fd8j0ntlcm91z4.cloudfront.net%2Fuser_38xzZboKViGWJOttwIXH07lWA1P%2Fhf_20261220_163442_f7a90499-0795-4fde-8b58-2ae8ab5382b1.png&w=2688&q=85",
    alt: "Silhouette of a listener",
    crop: "0,0,2688,1152,2688,1152",
    pos: ".75,.5",
  },
  C_CUT: {
    src: "https://images.higgs.ai/?default=1&output=webp&url=https%3A%2F%2Fd8j0ntlcm91z4.cloudfront.net%2Fuser_38xzZboKViGWJOttwIXH07lWA1P%2Fhf_20261220_163606_31125296-2b7f-4a15-a016-361a5e6e9943.png&w=2688&q=85",
    alt: "",
    crop: "0,0,2688,1152,2688,1152",
    pos: ".75,.5",
    isCut: true,
  },
  E: {
    src: "https://images.higgs.ai/?default=1&output=webp&url=https%3A%2F%2Fd8j0ntlcm91z4.cloudfront.net%2Fuser_38xzZboKViGWJOttwIXH07lWA1P%2Fhf_20261220_163447_f86f6658-8be4-4926-859b-3bae62beb2d0.png&w=2688&q=85",
    alt: "Walnut turntable",
    crop: "0,0,2688,1152,2688,1152",
    pos: ".62,.5",
  },
  F: {
    src: "https://images.higgs.ai/?default=1&output=webp&url=https%3A%2F%2Fd8j0ntlcm91z4.cloudfront.net%2Fuser_38xzZboKViGWJOttwIXH07lWA1P%2Fhf_20261220_163431_3a4c3728-e111-4935-9aa6-99d89e023465.png&w=2048&q=85",
    alt: "Studio microphone",
    crop: "0,1024,1024,1024,2048,2048",
    pos: ".5,.52",
  },
  G: {
    src: "https://images.higgs.ai/?default=1&output=webp&url=https%3A%2F%2Fd8j0ntlcm91z4.cloudfront.net%2Fuser_38xzZboKViGWJOttwIXH07lWA1P%2Fhf_20261220_163431_3a4c3728-e111-4935-9aa6-99d89e023465.png&w=2048&q=85",
    alt: "Portable radio",
    crop: "1024,1024,1024,1024,2048,2048",
    pos: ".6,.55",
  },
  wave: {
    src: "https://images.higgs.ai/?default=1&output=webp&url=https%3A%2F%2Fd8j0ntlcm91z4.cloudfront.net%2Fuser_38xzZboKViGWJOttwIXH07lWA1P%2Fhf_20261220_163453_20aee94c-6a72-4b6b-b6bf-3b2c4d8a3e48.png&w=2688&q=85",
    alt: "Particle sound wave",
    crop: "0,0,2688,1152,2688,1152",
    pos: ".5,.5",
  },
  portrait: {
    src: "https://images.higgs.ai/?default=1&output=webp&url=https%3A%2F%2Fd8j0ntlcm91z4.cloudfront.net%2Fuser_38xzZboKViGWJOttwIXH07lWA1P%2Fhf_20261220_163506_823a74fe-8553-4db3-a986-099cb1a144ad.png&w=1024&q=85",
    alt: "Studio founder portrait",
    crop: "0,0,1024,1024,1024,1024",
    pos: ".55,.36",
  },
};

function bez(x1: number, y1: number, x2: number, y2: number): (x: number) => number {
  const A = (a: number, b: number) => 1 - 3 * b + 3 * a;
  const B = (a: number, b: number) => 3 * b - 6 * a;
  const C = (a: number) => 3 * a;
  const cal = (t: number, a: number, b: number) => ((A(a, b) * t + B(a, b)) * t + C(a)) * t;
  const slope = (t: number, a: number, b: number) => 3 * A(a, b) * t * t + 2 * B(a, b) * t + C(a);

  return (x: number) => {
    if (x <= 0) return 0;
    if (x >= 1) return 1;
    let t = x;
    for (let i = 0; i < 8; i++) {
      const s = slope(t, x1, x2);
      if (Math.abs(s) < 1e-6) break;
      t -= (cal(t, x1, x2) - x) / s;
    }
    let lo = 0;
    let hi = 1;
    for (let i = 0; i < 20 && Math.abs(cal(t, x1, x2) - x) > 1e-5; i++) {
      if (cal(t, x1, x2) < x) lo = t;
      else hi = t;
      t = (lo + hi) / 2;
    }
    return cal(t, y1, y2);
  };
}

export const EASINGS: Record<EasingName, (x: number) => number> = {
  io: bez(0.65, 0, 0.35, 1),
  out: bez(0.22, 1, 0.36, 1),
  in: bez(0.55, 0, 0.9, 0.5),
  lin: (t) => t,
  t0: bez(0.2, 0, 0.05, 1),
  t4: bez(0.75, 0, 0.15, 1),
};

const R = (x: number, y: number, w: number, h: number): Rect => ({
  x: (x - G0.x) / G0.w,
  y: (y - G0.y) / G0.h,
  w: w / G0.w,
  h: h / G0.h,
});

export const STATES: StateLayout[] = [
  {},
  { A: R(60, 192, 386, 595), B: R(467, 192, 477, 595), C: R(966, 192, 414, 595) },
  {
    A: R(60, 192, 386, 343),
    card1: R(60, 558, 386, 229),
    B: R(467, 192, 477, 595),
    D: R(966, 192, 414, 277),
    C: R(966, 488, 414, 299),
  },
  { D: R(60, 192, 1320, 277), C: R(60, 488, 1320, 299) },
  { C: R(60, 192, 1320, 595) },
  { E: R(60, 192, 1320, 595) },
  { card2: R(60, 192, 722, 205), E: R(60, 418, 722, 369), F: R(803, 192, 577, 595) },
  { F: R(60, 192, 392, 595), card3: R(473, 192, 494, 595), G: R(988, 192, 392, 595) },
  {
    wave: R(60, 192, 1320, 235),
    F: R(60, 448, 392, 339),
    card3: R(473, 448, 494, 339),
    G: R(988, 448, 392, 339),
  },
  { wave: R(60, 552, 1320, 235), portrait: R(1046, 192, 334, 331), para: 1 },
  { wave: R(60, 800, 1320, 0), portrait: R(984, 559, 396, 228), para: 1 },
];

export const TRANSITIONS: Array<TransitionSpec | null> = [
  null,
  {
    seg: [
      { el: "A", f0: 0, f1: 22, e: "t0", from: "top" },
      { el: "B", f0: 4, f1: 26, e: "t0", from: "top" },
      { el: "C", f0: 6, f1: 28, e: "t0", from: "top" },
    ],
    text: [],
  },
  {
    seg: [
      { el: "A", f0: 0, f1: 32, e: "io" },
      { el: "C", f0: 0, f1: 32, e: "io" },
      { el: "D", f0: 0, f1: 32, e: "io", from: "top" },
      { el: "card1", f0: 0, f1: 32, e: "io", from: "bottom" },
    ],
    tie: [
      { el: "D", to: "C", side: "top" },
      { el: "card1", to: "A", side: "bottom" },
    ],
    text: [{ k: "card1", f0: 14, f1: 32 }],
  },
  {
    seg: [
      { el: "A", f0: 0, f1: 17, e: "in", to: "left" },
      { el: "card1", f0: 0, f1: 17, e: "in", to: "left" },
      { el: "B", f0: 0, f1: 29, e: "io", to: "left" },
      { el: "D", f0: 0, f1: 41, e: "io" },
      { el: "C", f0: 0, f1: 41, e: "io" },
    ],
    tie: [
      { el: "A", to: "B", side: "left" },
      { el: "card1", to: "B", side: "left" },
      { el: "D", to: "B", side: "right", grow: true },
      { el: "C", to: "B", side: "right", grow: true },
    ],
    text: [],
  },
  {
    seg: [
      { el: "D", f0: 0, f1: 20, e: "io", to: "top" },
      { el: "C", f0: 0, f1: 31, e: "io" },
    ],
    text: [{ k: "stmt", f0: 4, f1: 26 }],
  },
  {
    seg: [
      { el: "E", f0: 0, f1: 39, e: "t4", from: { dx: 1434 } },
      { el: "C", f0: 0, f1: 39, e: "t4", to: { dx: -1434 } },
    ],
    text: [],
  },
  {
    seg: [
      { el: "E", f0: 0, f1: 34, e: "io" },
      { el: "card2", f0: 0, f1: 34, e: "io", from: "top" },
      { el: "F", f0: 0, f1: 34, e: "io", from: "right" },
    ],
    tie: [{ el: "card2", to: "E", side: "top" }],
    text: [
      { k: "card2", f0: 13, f1: 31 },
      { k: "c2bodyFade", f0: 31, f1: 34 },
    ],
  },
  {
    seg: [
      { el: "card2", f0: 0, f1: 37, e: "io", to: { dx: -800 } },
      { el: "E", f0: 0, f1: 37, e: "io", to: { dx: -800 } },
      { el: "F", f0: 0, f1: 37, e: "io" },
      { el: "card3", f0: 0, f1: 37, e: "io", from: { dx: 965 } },
      { el: "G", f0: 0, f1: 37, e: "io", from: { dx: 965 } },
    ],
    tie: [
      { el: "E", to: "F", side: "left" },
      { el: "card2", to: "F", side: "left" },
    ],
    text: [
      { k: "num", f0: 13, f1: 21 },
      { k: "c3body", f0: 17, f1: 29 },
    ],
  },
  {
    seg: [
      { el: "wave", f0: 0, f1: 34, e: "io", from: "top" },
      { el: "F", f0: 0, f1: 34, e: "io" },
      { el: "card3", f0: 0, f1: 34, e: "io" },
      { el: "G", f0: 0, f1: 34, e: "io" },
    ],
    tie: [{ el: "wave", to: "F", side: "top" }],
    text: [],
  },
  {
    seg: [
      { el: "F", f0: 0, f1: 18, e: "in", to: "bottom" },
      { el: "card3", f0: 0, f1: 18, e: "in", to: "bottom" },
      { el: "G", f0: 0, f1: 18, e: "in", to: "bottom" },
      { el: "wave", f0: 0, f1: 39, e: "io" },
      { el: "portrait", f0: 10, f1: 39, e: "out", from: "top" },
    ],
    tie: [
      { el: "portrait", to: "wave", side: "top" },
      { el: "F", to: "wave", side: "bottom", push: true },
      { el: "card3", to: "wave", side: "bottom", push: true },
      { el: "G", to: "wave", side: "bottom", push: true },
    ],
    text: [{ k: "para", f0: 25, f1: 55 }],
  },
  {
    seg: [
      { el: "portrait", f0: 0, f1: 18, e: "io" },
      { el: "wave", f0: 0, f1: 18, e: "io" },
    ],
    text: [],
  },
];

const TRANSPOSE_SIDE: Record<Side, Side> = {
  top: "left",
  left: "top",
  bottom: "right",
  right: "bottom",
};

export function toPixelRect(f: Rect, layout: LayoutMetrics, phone: boolean): Rect {
  const norm = phone ? { x: f.y, y: f.x, w: f.h, h: f.w } : f;
  return {
    x: layout.gx + norm.x * layout.gw,
    y: layout.gy + norm.y * layout.gh,
    w: norm.w * layout.gw,
    h: norm.h * layout.gh,
  };
}

function offscreenRect(r: Rect, side: Side, layout: LayoutMetrics, phone: boolean): Rect {
  const resolved = phone ? TRANSPOSE_SIDE[side] : side;
  const o = { ...r };
  const margin = 4;
  if (resolved === "top") o.y = -r.h - margin;
  else if (resolved === "bottom") o.y = layout.ch + margin;
  else if (resolved === "left") o.x = -r.w - margin;
  else o.x = layout.cw + margin;
  return o;
}

function shiftRect(r: Rect, s: ShiftSpec, layout: LayoutMetrics, phone: boolean): Rect {
  if (phone) {
    return {
      ...r,
      x: r.x + ((s.dy || 0) / G0.h) * layout.gw,
      y: r.y + ((s.dx || 0) / G0.w) * layout.gh,
    };
  }
  return {
    ...r,
    x: r.x + (s.dx || 0) * layout.sx,
    y: r.y + (s.dy || 0) * layout.sy,
  };
}

function resolveEndpoint(
  spec: EndpointSpec,
  base: Rect | null,
  other: Rect | null,
  layout: LayoutMetrics,
  phone: boolean,
): Rect | null {
  if (spec === undefined) return base;
  if (typeof spec === "string") {
    return other ? offscreenRect(other, spec, layout, phone) : null;
  }
  if ("x" in spec) {
    return toPixelRect(spec, layout, phone);
  }
  return other ? shiftRect(other, spec, layout, phone) : null;
}

export function framesForTransition(k: number): number {
  const tr = TRANSITIONS[k];
  if (!tr) return 1;
  return Math.max(...tr.seg.map((s) => s.f1), ...tr.text.map((t) => t.f1), 1);
}

export function rectsFor(
  k: number,
  f: number,
  tileIds: readonly TileId[],
  layout: LayoutMetrics,
  phone: boolean,
): Partial<Record<TileId, Rect | null>> {
  const from = STATES[k - 1] || {};
  const to = STATES[k] || {};
  const tr = TRANSITIONS[k];
  const out: Partial<Record<TileId, Rect | null>> = {};

  if (!tr) return out;

  for (const el of tileIds) {
    const a = from[el] ? toPixelRect(from[el] as Rect, layout, phone) : null;
    const b = to[el] ? toPixelRect(to[el] as Rect, layout, phone) : null;
    out[el] = a && b && !tr.seg.some((s) => s.el === el) ? b : null;
  }

  for (const s of tr.seg) {
    const a = from[s.el] ? toPixelRect(from[s.el] as Rect, layout, phone) : null;
    const b = to[s.el] ? toPixelRect(to[s.el] as Rect, layout, phone) : null;
    const r0 = resolveEndpoint(s.from, a, b, layout, phone);
    const r1 = resolveEndpoint(s.to, b, a, layout, phone);
    if (s.after && f < s.f0) continue;
    const lt = Math.min(1, Math.max(0, (f - s.f0) / (s.f1 - s.f0)));
    let p = EASINGS[s.e](lt);
    if (s.hold !== undefined) {
      p = f < s.hold ? 0 : Math.min(1, (f - s.hold) / (s.f1 - s.hold));
    }
    const baseRect = out[s.el] && s.props ? { ...(out[s.el] as Rect) } : r0 || r1 ? { ...(r0 || r1)! } : null;
    if (!baseRect || !r0 || !r1) continue;
    if (s.props && !out[s.el]) continue;
    const keys = s.props || (["x", "y", "w", "h"] as Array<keyof Rect>);
    for (const key of keys) {
      baseRect[key] = r0[key] + (r1[key] - r0[key]) * p;
    }
    out[s.el] = baseRect;
  }

  for (const t of tr.tie || []) {
    const me = out[t.el];
    const nb = out[t.to];
    if (!me || !nb) continue;
    const side = phone ? TRANSPOSE_SIDE[t.side] : t.side;
    const gx = 21 * (phone ? layout.gw / G0.h : layout.sx);
    const gy = 21 * (phone ? layout.gh / G0.w : layout.sy);
    if (t.grow) {
      const targetRect = to[t.el];
      if (!targetRect) continue;
      const tg = toPixelRect(targetRect as Rect, layout, phone);
      if (side === "right") {
        const far = me.x + me.w;
        const nx = Math.max(tg.x, nb.x + nb.w + gx);
        me.x = nx;
        me.w = far - nx;
      } else {
        const far = me.y + me.h;
        const ny = Math.max(tg.y, nb.y + nb.h + gy);
        me.y = ny;
        me.h = far - ny;
      }
      continue;
    }
    if (side === "top") {
      const v = nb.y - gy - me.h;
      me.y = t.push ? Math.min(me.y, v) : v;
    } else if (side === "bottom") {
      const v = nb.y + nb.h + gy;
      me.y = t.push ? Math.max(me.y, v) : v;
    } else if (side === "left") {
      const v = nb.x - gx - me.w;
      me.x = t.push ? Math.min(me.x, v) : v;
    } else {
      const v = nb.x + nb.w + gx;
      me.x = t.push ? Math.max(me.x, v) : v;
    }
  }

  return out;
}

export function textProgress(key: TextKey, k: number, f: number): number {
  const st = TEXT_STATE[key];
  if (k < st) return 0;
  if (k > st) return 1;
  const t = TRANSITIONS[k]?.text.find((cue) => cue.k === key);
  if (!t) return 1;
  return Math.min(1, Math.max(0, (f - t.f0) / (t.f1 - t.f0)));
}
