package com.george.w27wall;

/**
 * Живые сцены: обои, которые рисует видеокарта телефона в момент показа, а не видеоролик.
 * Каждая сцена — фрагментный шейдер. Сюжет uU: 0→1 — внешний экран, 1→2 — внутренний.
 * Сцена пересчитывается только во время анимации; в покое на экране готовый кадр.
 * Единица длины — половина высоты экрана; 0 — центр, то есть линия сгиба.
 */
final class LiveScenes {

    static final String VS =
            "attribute vec2 aPos;\n" +
            "void main() { gl_Position = vec4(aPos, 0.0, 1.0); }\n";

    private static final String HEAD =
            "#ifdef GL_FRAGMENT_PRECISION_HIGH\n" +
            "precision highp float;\n" +
            "#else\n" +
            "precision mediump float;\n" +
            "#endif\n" +
            "uniform vec2 uRes;\n" +
            "uniform float uU;\n" +
            "uniform float uT;\n" +
            "uniform float uD;\n" +
            "uniform float uDim;\n" +
            "float sm(float a, float b, float x) { float t = clamp((x - a) / (b - a), 0.0, 1.0); return t * t * (3.0 - 2.0 * t); }\n" +
            "float h11(float p) { p = fract(p * 0.1031); p *= p + 33.33; p *= p + p; return fract(p); }\n" +
            "float h21(vec2 p) { vec3 p3 = fract(vec3(p.xyx) * 0.1031); p3 += dot(p3, p3.yzx + 33.33); return fract((p3.x + p3.y) * p3.z); }\n" +
            "float vnoise(vec2 p) { vec2 i = floor(p), f = fract(p); vec2 w = f * f * (3.0 - 2.0 * f);\n" +
            "  return mix(mix(h21(i), h21(i + vec2(1.0, 0.0)), w.x), mix(h21(i + vec2(0.0, 1.0)), h21(i + vec2(1.0, 1.0)), w.x), w.y); }\n" +
            "float fbm(vec2 p) { float s = 0.0, a = 0.5; for (int i = 0; i < 4; i++) { s += a * vnoise(p); p = p * 2.03 + vec2(17.1, 9.7); a *= 0.5; } return s; }\n" +
            "";

    private static final String TAIL =
            "void main() {\n" +
            "  float S = uRes.y * 0.5;\n" +
            "  float px = 1.0 / S;\n" +
            "  vec2 p = (gl_FragCoord.xy - 0.5 * uRes) / S;\n" +
            "  vec3 c = shade(p.x, p.y, px);\n" +
            "  c = 1.0 - exp(-c * 1.15);\n" +
            "  c = pow(clamp(c, 0.0, 1.0), vec3(1.0 / 1.08));\n" +
            "  c += (h21(gl_FragCoord.xy) - 0.5) / 255.0;\n" +
            "  gl_FragColor = vec4(c * (1.0 - uDim), 1.0);\n" +
            "}\n" +
            "";

    /** «Разлом»: трещина бежит по камню и пускает молнии; на внутреннем экране молнии разбегаются почти до краёв. */
    private static final String RIFT =
            "float jag(float y) {\n" +
            "  return 0.010 * sin(y * 21.0 + 0.3) + 0.005 * sin(y * 47.0 + 1.1) + 0.0025 * sin(y * 113.0 + 2.0) + 0.0012 * sin(y * 271.0);\n" +
            "}\n" +
            "vec3 heat(float h) {\n" +
            "  h = clamp(h, 0.0, 1.8);\n" +
            "  return vec3(1.0, 0.30, 0.05) * sm(0.0, 0.55, h) + vec3(0.0, 0.45, 0.20) * sm(0.35, 1.0, h) + vec3(0.0, 0.22, 0.60) * sm(0.9, 1.7, h);\n" +
            "}\n" +
            "float segd(vec2 p, vec2 a, vec2 b, out float t) {\n" +
            "  vec2 pa = p - a, ba = b - a;\n" +
            "  t = clamp(dot(pa, ba) / max(dot(ba, ba), 1e-9), 0.0, 1.0);\n" +
            "  return length(pa - ba * t);\n" +
            "}\n" +
            "// точка молнии на расстоянии s вдоль неё\n" +
            "vec2 boltAt(vec2 o, float ang, float len, float seed, float s) {\n" +
            "  float seg = len / 14.0;\n" +
            "  vec2 a = o;\n" +
            "  float lat = 0.0;\n" +
            "  for (int k = 0; k < 14; k++) {\n" +
            "    float j = (h11(seed * 7.13 + float(k) * 1.37) - 0.5) * 1.2 * min(1.0, 0.35 + 0.3 * float(k)) - clamp(lat / (seg * 1.5), -0.8, 0.8);\n" +
            "    lat += seg * sin(j);\n" +
            "    vec2 d = vec2(cos(ang + j), sin(ang + j));\n" +
            "    if (s <= seg) return a + d * s;\n" +
            "    a += d * seg;\n" +
            "    s -= seg;\n" +
            "  }\n" +
            "  return a;\n" +
            "}\n" +
            "// молния: ломаная из 10 отрезков с изломами; vis — сколько её уже проросло. x — ядро, y — ореол\n" +
            "vec2 bolt(vec2 p, vec2 o, float ang, float len, float vis, float seed, float w0, float px) {\n" +
            "  if (vis <= 0.0) return vec2(0.0);\n" +
            "  vec2 dir = vec2(cos(ang), sin(ang));\n" +
            "  vec2 q = p - o;\n" +
            "  float al = dot(q, dir);\n" +
            "  if (al < -0.04 || al > vis + 0.04) return vec2(0.0);\n" +
            "  if (abs(dot(q, vec2(-dir.y, dir.x))) > 0.25 * len + 0.03) return vec2(0.0);\n" +
            "  float seg = len / 14.0;\n" +
            "  vec2 a = o;\n" +
            "  float s0 = 0.0, core = 0.0, halo = 0.0;\n" +
            "  float lat = 0.0;\n" +
            "  for (int k = 0; k < 14; k++) {\n" +
            "    if (s0 >= vis) break;\n" +
            "    float j = (h11(seed * 7.13 + float(k) * 1.37) - 0.5) * 1.2 * min(1.0, 0.35 + 0.3 * float(k)) - clamp(lat / (seg * 1.5), -0.8, 0.8);   // изломы, но без увода в сторону\n" +
            "    lat += seg * sin(j);\n" +
            "    vec2 b = a + seg * vec2(cos(ang + j), sin(ang + j));\n" +
            "    float l = min(seg, vis - s0);\n" +
            "    float t;\n" +
            "    float d = segd(p, a, a + (b - a) * (l / seg), t);\n" +
            "    float s = s0 + t * l;\n" +
            "    float taper = 1.0 - 0.85 * sqrt(s / len);\n" +
            "    float w = w0 * taper;\n" +
            "    float we = max(w, px * 0.7);\n" +
            "    float tip = 1.0 + 1.2 * exp(-(vis - s) / 0.015);\n" +
            "    core = max(core, exp(-(d / we) * (d / we)) * (w / we) * tip);\n" +
            "    halo = max(halo, exp(-d / (0.004 + 0.012 * taper)) * taper * tip);\n" +
            "    a = b;\n" +
            "    s0 += seg;\n" +
            "  }\n" +
            "  return vec2(core, halo);\n" +
            "}\n" +
            "vec3 shade(float x, float y, float px) {\n" +
            "  float a = clamp(uU, 0.0, 1.0);\n" +
            "  float b = clamp(uU - 1.0, 0.0, 1.0);\n" +
            "  float I = (0.25 + 0.75 * sm(0.0, 1.0, a)) * (1.0 + 0.35 * b);\n" +
            "  vec3 warm = vec3(1.0, 0.62, 0.30);\n" +
            "  // главный разлом рождается в точке и бежит вверх и вниз\n" +
            "  float y0 = 0.18;\n" +
            "  float R = 1.35 * sm(0.0, 0.8, a);\n" +
            "  float vis = sm(0.0, 0.06, R - abs(y - y0));\n" +
            "  float j = jag(y);\n" +
            "  float w = (0.0011 + 0.0009 * a + 0.0016 * b) * vis;\n" +
            "  float side = x < j ? -1.0 : 1.0;\n" +
            "  float d = max(abs(x - j) - w, 0.0);\n" +
            "  // камень\n" +
            "  vec2 sp = vec2(x, y);\n" +
            "  float g0 = fbm(sp * 7.0);\n" +
            "  float gx = fbm((sp + vec2(0.004, 0.0)) * 7.0);\n" +
            "  float gy = fbm((sp + vec2(0.0, 0.004)) * 7.0);\n" +
            "  vec3 n = normalize(vec3((g0 - gx) * 2.6, (g0 - gy) * 2.6, 1.0));\n" +
            "  float grain = h21(floor(sp * 1100.0));\n" +
            "  float alb = 0.030 + 0.024 * g0 + 0.007 * grain;\n" +
            "  vec3 Lk = normalize(vec3(-0.35, 0.8, 0.55));\n" +
            "  float top = 0.55 + 0.45 * sm(-1.1, 1.0, y);\n" +
            "  vec3 col = alb * (0.35 + 1.5 * max(dot(n, Lk), 0.0) * top) * vec3(0.86, 0.91, 1.0);\n" +
            "  vec3 H = normalize(Lk + vec3(0.0, 0.0, 1.0));\n" +
            "  col += 0.010 * pow(max(dot(n, H), 0.0), 40.0) * top;\n" +
            "  // свет разлома на рельефе\n" +
            "  float reach = 0.018 + 0.03 * b + 0.016 * a;\n" +
            "  float lam = max(dot(n, normalize(vec3(-side, 0.0, 0.5))), 0.0);\n" +
            "  col += warm * I * vis * exp(-d / reach) * (0.05 + 0.55 * lam) * (0.3 + 18.0 * alb);\n" +
            "  float chip = 0.6 + 0.8 * vnoise(vec2(y * 70.0, side * 4.0));\n" +
            "  col += warm * I * vis * exp(-d / 0.0012) * 0.6 * chip;\n" +
            "  // сам разлом\n" +
            "  float ins = sm(-px, px, w - abs(x - j));\n" +
            "  float hot = exp(-((x - j) / max(w, 1e-5)) * ((x - j) / max(w, 1e-5)) * 0.8);\n" +
            "  col = mix(col, heat((0.7 + 0.8 * hot) * I) * (0.6 + 0.7 * hot) * (0.85 + 0.3 * vnoise(vec2(y * 40.0, 1.0))), ins);\n" +
            "  float glow = I * (0.15 + 0.05 * b) * exp(-d / (0.010 + 0.016 * a + 0.010 * b)) * vis;\n" +
            "  col += glow * warm;\n" +
            "  // молнии: веером от разлома, на внутреннем экране прорастают дальше и ветвятся\n" +
            "  float edge = sm(0.90, 0.76, abs(x)) * sm(0.99, 0.86, abs(y));\n" +
            "  float cBest = 0.0, hSum = 0.0;\n" +
            "  // мелкие изломы на всех масштабах — линии не похожи на прямые палочки\n" +
            "  vec2 pw = vec2(x, y) + 0.0045 * vec2(vnoise(vec2(x, y) * 70.0) - 0.5, vnoise(vec2(x, y) * 70.0 + 13.0) - 0.5)\n" +
            "                       + 0.0016 * vec2(vnoise(vec2(x, y) * 230.0 + 5.0) - 0.5, vnoise(vec2(x, y) * 230.0 + 29.0) - 0.5);\n" +
            "  for (int i = 0; i < 14; i++) {\n" +
            "    float fi = float(i);\n" +
            "    float hy = h11(fi * 3.7 + 1.1), hl = h11(fi * 8.3 + 0.4), ht = h11(fi * 2.9 + 5.1), hd = h11(fi * 6.1 + 3.3), hc = h11(fi * 4.4 + 7.2);\n" +
            "    float yi = -0.78 + 1.56 * (fi + 0.2 + 0.6 * hy) / 14.0;          // неровный шаг\n" +
            "    float sd = (mod(fi, 2.0) < 1.0 ? 1.0 : -1.0) * (h11(floor(fi / 2.0) * 5.1 + 0.7) < 0.5 ? 1.0 : -1.0);   // в каждой паре — одна влево, одна вправо\n" +
            "    float t = 0.75 * yi + (ht - 0.5) * 0.14;                         // веером: верхние уходят вверх, нижние вниз\n" +
            "    float ang = sd > 0.0 ? t : 3.14159 - t;\n" +
            "    vec2 o = vec2(jag(yi), yi);\n" +
            "    float Lmax = (0.80 - abs(jag(yi))) / max(cos(t), 0.5) * (0.68 + 0.32 * hl);\n" +
            "    Lmax = min(Lmax, (0.95 - abs(yi)) / max(abs(sin(t)), 0.05));      // и не выше/ниже края\n" +
            "    float Lc = hc > 0.3 ? 0.06 + 0.16 * (hc - 0.3) / 0.7 : 0.0;   // на внешнем — не все и разной длины\n" +
            "    float g = clamp((R - abs(yi - y0)) / 0.25, 0.0, 1.0);\n" +
            "    float gb = clamp((b - 0.15 * hd) / (1.0 - 0.15 * hd), 0.0, 1.0);\n" +
            "    float vis = mix(Lc * g, Lmax, gb);\n" +
            "    float seed = fi + 0.5;\n" +
            "    if (vis <= 0.0) continue;\n" +
            "    vec2 dq = pw - o;                                                // пиксель далеко от всей ветки — пропускаем её целиком\n" +
            "    float al0 = dot(dq, vec2(cos(ang), sin(ang)));\n" +
            "    if (al0 < -0.12 || al0 > vis + 0.12 || abs(dot(dq, vec2(-sin(ang), cos(ang)))) > 0.25 * Lmax + 0.16) continue;\n" +
            "    vec2 m = bolt(pw, o, ang, Lmax, vis, seed, 0.0022, px);\n" +
            "    float br = 0.65 + 0.35 * hl;\n" +
            "    cBest = max(cBest, m.x * br);\n" +
            "    hSum += m.y * br;\n" +
            "    // ответвления под острым углом, дальше от основания — короче\n" +
            "    for (int k = 0; k < 3; k++) {\n" +
            "      float fk = float(k);\n" +
            "      float hk = h11(seed * 13.1 + fk * 5.7);\n" +
            "      float s1 = Lmax * (0.22 + 0.22 * fk + 0.08 * hk);\n" +
            "      if (vis <= s1) continue;\n" +
            "      vec2 o2 = boltAt(o, ang, Lmax, seed, s1);\n" +
            "      float up = h11(seed * 2.3 + fk * 3.1) < 0.5 ? 1.0 : -1.0;\n" +
            "      float a2 = ang + up * (0.30 + 0.18 * hk);\n" +
            "      float L2 = Lmax * (0.26 - 0.06 * fk) * (0.7 + 0.4 * hk);\n" +
            "      vec2 m2 = bolt(pw, o2, a2, L2, min(vis - s1, L2), seed * 3.3 + fk * 1.7, 0.0009, px);\n" +
            "      cBest = max(cBest, m2.x * br * 0.85);\n" +
            "      hSum += m2.y * 0.7 * br;\n" +
            "    }\n" +
            "  }\n" +
            "  float fade = edge * I;\n" +
            "  col += heat(1.35) * cBest * fade * 1.1 + warm * hSum * fade * 0.16;\n" +
            "  return col;\n" +
            "}\n" +
            "";

    /** «Ртуть»: капли стекаются в одну; при раскрытии она тянется поперёк сгиба и рвётся на две. */
    private static final String MERCURY =
            "// капли: xy — центр, z — радиус, w — вытянутость по x (1 — круглая)\n" +
            "vec4 B0, B1, B2, B3, B4, B5, B6, B7;\n" +
            "float ball(vec2 p, vec4 b) {\n" +
            "  if (b.z <= 0.0) return 0.0;\n" +
            "  vec2 d = (p - b.xy) * vec2(1.0 / b.w, b.w);\n" +
            "  return b.z * b.z / max(dot(d, d), 1e-6);\n" +
            "}\n" +
            "float field(vec2 p) {\n" +
            "  return ball(p, B0) + ball(p, B1) + ball(p, B2) + ball(p, B3) + ball(p, B4) + ball(p, B5) + ball(p, B6) + ball(p, B7);\n" +
            "}\n" +
            "float eout(float t) { t = clamp(t, 0.0, 1.0); return 1.0 - (1.0 - t) * (1.0 - t) * (1.0 - t); }\n" +
            "void setup() {\n" +
            "  float a = clamp(uU, 0.0, 1.0);\n" +
            "  float b = clamp(uU - 1.0, 0.0, 1.0);\n" +
            "  float R0 = 0.30;\n" +
            "  B0 = B1 = B2 = B3 = B4 = B5 = B6 = B7 = vec4(0.0, 0.0, 0.0, 1.0);\n" +
            "  if (b <= 0.0) {\n" +
            "    // внешний экран: мелкие капли стекаются в одну большую\n" +
            "    float tc = a * 2.4;\n" +
            "    float grow = sm(0.35, 1.7, tc);\n" +
            "    float wob = 0.10 * sin((tc - 1.2) * 11.0) * exp(-max(tc - 1.2, 0.0) * 2.6) * sm(1.0, 1.3, tc);\n" +
            "    B0 = vec4(0.0, 0.0, R0 * sqrt(grow), 1.0 + wob);\n" +
            "    for (int i = 0; i < 7; i++) {\n" +
            "      float fi = float(i);\n" +
            "      float th = fi * 0.8976 + 0.4 + (h11(fi * 3.1) - 0.5) * 0.5;\n" +
            "      float rho = 0.30 + 0.20 * h11(fi * 5.7 + 1.0);\n" +
            "      float dl = 0.10 * fi * 0.5 + 0.15 * h11(fi * 7.3);\n" +
            "      float e = eout((tc - dl) / (1.15 + 0.3 * h11(fi * 2.2)));\n" +
            "      vec2 c = vec2(cos(th), sin(th)) * vec2(rho * 0.9, rho * 1.6) * (1.0 - e);\n" +
            "      float r = (0.045 + 0.05 * h11(fi * 9.1 + 2.0)) * sm(0.0, 0.25, tc - dl * 0.5) * (1.0 - sm(1.3, 1.9, tc));\n" +
            "      r *= sm(R0 * 0.35, R0 * 1.05, length(c));            // внутри большой капли — уже её часть, без бугров\n" +
            "      vec4 v = vec4(c, r, 1.0);\n" +
            "      if (i == 0) B1 = v; else if (i == 1) B2 = v; else if (i == 2) B3 = v; else if (i == 3) B4 = v;\n" +
            "      else if (i == 4) B5 = v; else if (i == 5) B6 = v; else B7 = v;\n" +
            "    }\n" +
            "  } else {\n" +
            "    // внутренний экран: капля тянется поперёк сгиба и рвётся на две\n" +
            "    float ti = b * 3.0;\n" +
            "    float X = 0.45 * (1.0 - exp(-ti * 3.0) * (cos(ti * 4.2) + 0.55 * sin(ti * 4.2)));\n" +
            "    float r = mix(R0 * 0.7071, 0.25, sm(0.0, 0.8, ti));\n" +
            "    float snap = sm(0.18, 0.5, ti);\n" +
            "    float wob = 0.16 * sin(ti * 13.0 + 0.6) * exp(-ti * 2.4) * snap;\n" +
            "    B0 = vec4(-X, 0.0, r, 1.0 + wob);\n" +
            "    B1 = vec4(X, 0.0, r, 1.0 + wob);\n" +
            "    // перемычка: пока капли рядом, держит их вместе, потом рвётся\n" +
            "    B2 = vec4(0.0, 0.0, 0.0, 1.0);\n" +
            "    // брызги: в момент разрыва из перемычки выскакивают бусинки и, прокатившись, замирают между каплями\n" +
            "    float ts = ti - 0.34;\n" +
            "    for (int i = 0; i < 3; i++) {\n" +
            "      float fi = float(i);\n" +
            "      vec2 dst = i == 0 ? vec2(-0.07, 0.31) : (i == 1 ? vec2(0.09, -0.27) : vec2(0.02, 0.55));\n" +
            "      float dur = 0.8 + 0.3 * fi;\n" +
            "      float e = eout(ts / dur);\n" +
            "      float sq = 1.0 + 0.25 * sin(clamp(ts / dur, 0.0, 1.0) * 9.0) * (1.0 - e);\n" +
            "      float rr = (i == 2 ? 0.018 : 0.03) * sm(0.0, 0.08, ts);\n" +
            "      vec4 v = vec4(dst * e, rr, sq);\n" +
            "      if (i == 0) B3 = v; else if (i == 1) B4 = v; else B5 = v;\n" +
            "    }\n" +
            "  }\n" +
            "}\n" +
            "vec3 env(vec3 r) {\n" +
            "  // студия: светлое «небо» сверху, тёмный пол снизу, тонкая светлая линия горизонта и софтбокс спереди сверху\n" +
            "  float y = r.y;\n" +
            "  vec3 sky = mix(vec3(0.95, 0.97, 1.0), vec3(0.30, 0.32, 0.36), sm(0.0, 0.9, y));\n" +
            "  vec3 ground = mix(vec3(0.34, 0.34, 0.36), vec3(0.07, 0.07, 0.08), sm(0.0, 0.45, -y));\n" +
            "  vec3 c = y > 0.0 ? sky : ground;\n" +
            "  c += vec3(1.2) * exp(-abs(y - 0.01) / 0.012);                                   // линия горизонта\n" +
            "  float front = sm(0.0, 0.55, r.z);\n" +
            "  vec3 studio = mix(vec3(0.10, 0.104, 0.115), vec3(1.05, 1.08, 1.12), sm(-0.55, 0.75, r.y));\n" +
            "  studio *= 1.0 - 0.55 * exp(-((r.y + 0.12) * (r.y + 0.12)) / 0.004);                      // тёмная полоса — отражение края стола   // тёмная студия спереди, светлее кверху\n" +
            "  c = mix(c, studio, front);\n" +
            "  vec2 sbp = (r.xy - vec2(-0.22, 0.30)) / vec2(0.26, 0.15);\n" +
            "  float sb = sm(1.0, 0.7, max(abs(sbp.x), abs(sbp.y))) * sm(0.1, 0.5, r.z);\n" +
            "  c += vec3(1.5, 1.52, 1.56) * sb;\n" +
            "  vec2 sb2 = (r.xy - vec2(0.30, -0.28)) / vec2(0.10, 0.22);\n" +
            "  c += vec3(0.35, 0.37, 0.40) * sm(1.0, 0.6, max(abs(sb2.x), abs(sb2.y))) * sm(0.1, 0.5, r.z);   // слабый контровой снизу справа\n" +
            "  return c;\n" +
            "}\n" +
            "vec3 shade(float x, float y, float px) {\n" +
            "  setup();\n" +
            "  vec2 p = vec2(x, y);\n" +
            "  vec3 bg = vec3(0.004, 0.0045, 0.006) + vec3(0.010, 0.011, 0.013) * sm(1.2, 0.0, length(p * vec2(1.0, 0.7)));\n" +
            "  float F = field(p);\n" +
            "  if (F < 0.6) return bg;\n" +
            "  float e = px * 2.0;\n" +
            "  float Fx = field(p + vec2(e, 0.0)), Fy = field(p + vec2(0.0, e));\n" +
            "  vec2 gF = vec2(Fx - F, Fy - F) / e;\n" +
            "  float m = clamp((F - 1.0) / max(length(gF) * px, 1e-6) + 0.5, 0.0, 1.0);\n" +
            "  // купол: высота sqrt(1 - 1/F), нормаль — из её наклона\n" +
            "  float q = max(1.0 - 1.0 / max(F, 1.0), 1e-4);\n" +
            "  float h = pow(q, 0.35);                                 // плоская верхушка, крутой край — как у тяжёлой капли\n" +
            "  vec2 gh = gF * 0.35 * pow(q, -0.65) / (max(F, 1.0) * max(F, 1.0)) * 0.20;\n" +
            "  vec3 n = normalize(vec3(-gh, 1.0));\n" +
            "  vec3 v = vec3(0.0, 0.0, -1.0);\n" +
            "  vec3 r = reflect(v, n);\n" +
            "  float fres = 0.80 + 0.20 * pow(1.0 - max(n.z, 0.0), 5.0);\n" +
            "  vec3 c = env(r) * fres * vec3(0.86, 0.88, 0.91);\n" +
            "                      // у самого края — тень от собственного изгиба\n" +
            "  return mix(bg, c, m);\n" +
            "}\n" +
            "";

    private static boolean rift(String id) { return "rift3".equals(id) || "rift2".equals(id) || "rift".equals(id); }
    private static boolean mercury(String id) { return "mercury".equals(id); }

    /** Исходник шейдера сцены или null, если такой сцены нет. */
    static String source(String id) {
        if (rift(id)) return HEAD + RIFT + TAIL;           // «rift», «rift2» — прежние версии, ставим новую
        if (mercury(id)) return HEAD + MERCURY + TAIL;
        return null;
    }

    /** В покое сцены не перерисовываются — постоянная перерисовка большого экрана тормозила телефон. */
    static boolean animatesAtRest(String id) { return false; }

    /** На каком экране сцена живая. */
    static boolean onScreen(String id, boolean inner) { return source(id) != null; }

    /** Длительность анимации. */
    static long duration(String id, boolean inner) { return inner ? 3000 : 2400; }

    /** Сюжет в момент p (0..1) анимации. */
    static float story(String id, boolean inner, float p) {
        p = Math.max(0f, Math.min(1f, p));
        if (mercury(id)) return inner ? 1f + p : p;          // у ртути своя физика по времени — сюжет идёт ровно
        double q = 1 - p;
        if (inner) return (float) (1.0 + (1.0 - Math.pow(q, 8) - 8.0 * p * Math.pow(q, 7)));   // основное — пока телефон раскрывается
        return (float) (1.0 - Math.pow(q, 3));
    }

    private LiveScenes() { }
}
