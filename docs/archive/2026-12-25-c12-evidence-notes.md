# C12 概率校准与周期去伪：一手文献证据笔记

> 访问日期：2026-12-26（Asia/Shanghai）
> 性质：只读文献调研；本文件是 C12 批次唯一允许写入的文件，不改业务代码、目录 JSON 或测试。
> 范围：`scripts/build_special_catalog.py` 的 30 个特殊天体（`catalog_special_v11.json`）及 `docs/04` / `data/sources_manifest.csv` 已登记的火星尘暴来源。

## 0. 方法说明

- 检索：WebSearch + WebFetch（浏览器式抓取）；HTTP 复核：`curl.exe` / PowerShell `Invoke-WebRequest` 带真实浏览器 UA
  `Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Safari/537.36`，记录状态码与页面 `<title>`。
- DOI 元数据复核：`https://api.crossref.org/works/<DOI>`（返回 JSON 的 title / container-title / issued），用于出版社页面反爬（403/503）时的权威题录核对。
- 记录口径：状态码 200 表示带 UA 实际取回页面或元数据；WebFetch 成功但 curl 被反爬拦截的，单独注明；未实际访问或无法核验的链接不进入正式证据字段，只登记在「第 5 节 核验失败或受限链接记录」。
- 离线归档：`data/raw/` 已落盘文件只作交叉核对（如 `data/raw/papers/mars_dust_climatology_2014.html`，338,573 bytes，与 manifest 一致）；NASA 行星 Fact Sheet 归档页不含卫星表，卫星周期改从 NASA NSSDC 卫星 Fact Sheet 在线核验。
- 文中 `周期小时 = 周期天数 × 24`；`24h 至少一次概率 = 1 - exp(-rate × 1)`。

## 1. 结论摘要

1. **可校准 POISSON 白名单只有 1 个：`bh_sgr_a`（Sgr A*）**。依据 GRAVITY Collaboration 2023 的原文「flares of ten times the quiescent flux occurring once to twice per day」；建议 `mode="POISSON", calibrated=true, ratePerDayMin=1.0, ratePerDayMax=2.0`，中点 1.5 次/天，24 h 至少一次概率 77.7%（显示 78%）。文献另有更宽口径「~4–5 次/天」（5–10 mJy 亮态，0.5–2 h），仅作敏感性说明，不进入主速率区间。
2. **其余 29 个对象全部不给 Poisson 日概率**：有活动语义的 14 个（M87*、3C 273、两颗磁星、两颗再发新星、7 个遗迹/脉冲星、银河系观测面）为 `mode="WATCH", calibrated=false, probability=null`；其余 15 个为确定性气候/轨道对象，保持 `DETERMINISTIC`、`probabilityBase=0` 且不输出概率。
3. **周期去伪**：无物理依据的 8760 h（1 年）、720 h（30 天）、168 h（7 天）、2160 h、913 h、24 h 正弦温度振荡全部撤销；保留并核验真实轨道/太阳日/进动周期（见 3.3）。`periodHours` 无依据对象建议写 24.0 作为引擎窗口占位（避免除零），同时 `periodKind="NONE"`、`swingK=0.0`。
4. **`probabilityBase` 中 5 个非零值（Sgr A* 55、M87* 34、3C 273 30、SGR 1806-20 25、SGR J1935+2154 20）均无文献依据**，其余 25 个为 0；C12 实现时应移除或停用；`SpecialWeatherEngine.kt` 中 M87* 的 pill 文案「磁场 4 年翻转」与 `build_special_catalog.py` 的「磁场 定期翻转」不一致，且文献表述是「2017 年单向螺旋，2018 年趋稳，2021 年反向」，不是 4 年周期振荡，建议统一为不含周期暗示的表述。
5. **未能在本轮找到可核验来源的既有陈述**：SGR J1935+2154 的「提前约 8.6 秒」、SGR 1806-20 的「380 秒」精确总时长（可由 ~50 个 7.56 s 脉冲周期推算约 378 s）、SS 433 章动 6.28 天、Eta Car 5.54 年、Betelgeuse 400 天/6 年、3C 273 的 2160 h 与 30% 概率。这些不进入正式证据字段（详见第 6 节）。

## 2. 逐对象证据

### 2.1 Sgr A*（`bh_sgr_a`）

| 论断 | 文献原文数值与口径 | 精确 URL 或 DOI | HTTP 验证（状态码 / 标题 / 日期） |
|---|---|---|---|
| 近红外耀发频率 | GRAVITY Collaboration 2023（arXiv:2307.11821）引言原文：「The NIR emission of Sgr A* is highly variable, with flares of ten times the quiescent flux occurring once to twice per day (Dodds-Eden et al. 2011; Witzel et al. 2018; GRAVITY Collaboration 2020c).」口径：约为宁静态 10 倍的亮耀发 | https://arxiv.org/abs/2307.11821 | 200；[2307.11821] Polarimetry and Astrometry of NIR Flares as Event Horizon Scale, Dynamical Probes for the Mass of Sgr A*；2026-12-26 |
| 更宽口径（亮态峰） | Fazio et al. 2018（ApJ 864, 58）原文：「the source has no separate flaring state. Brighter flux density levels (~5–10 mJy) occur about 4–5 times per day (Witzel et al. 2012; Hora et al. 2014). These events have a duration of ~0.5 to 2 hours with substantial temporal substructure including variations on timescales of 47 s」 | https://arxiv.org/abs/1807.07599 ；DOI https://doi.org/10.3847/1538-4357/aad4a2 | arXiv 200（Multiwavelength Light Curves of Two Remarkable Sagittarius A* Flares）；Crossref 200（ApJ，2018-08-30）；2026-12-26 |
| 单次持续时间 | von Fellenberg et al. 2023（A&A 669, L17）摘要：「all flares share a common, exponential impulse response ... with an exponential time constant τ ~ 15 minute ... the characteristic timescale of the intrinsic variability (tens of minutes)」；该文样本为 Spitzer 25 个 4.5 μm 耀发 + Chandra 24 个 X 射线耀发 | https://arxiv.org/abs/2301.02558 ；https://www.aanda.org/articles/aa/full_html/2023/01/aa45575-22/aa45575-22.html ；DOI https://doi.org/10.1051/0004-6361/202245575 | arXiv 200（[2301.02558] General relativistic effects and the near-infrared and X-ray variability of Sgr A* I）；A&A 页面 WebFetch 成功（A&A 669, L17, 2023-01-18；curl 直取 403）；Crossref 200；2026-12-26 |
| 耀发事件时长（GRAVITY 2018-07-22 耀发） | Matsumoto et al. 2020（MNRAS 497, 2385）正文：「The duration of the flare and the angular extent of the partial loop are ≃ 30 min ≃ 90 (r_g/c)」 | https://arxiv.org/abs/2004.13029 ；DOI https://doi.org/10.1093/mnras/staa2095 | arXiv 200（The origin of hotspots around Sgr A*: Orbital or pattern motion?）；HTML 正文 200 并取到上述原句；Crossref 200；2026-12-26 |
| 是否不规则 / 无固定周期 | Witzel et al. 2018（ApJ 863, 15）：「characteristic coherence timescale of Sgr A* is τb = 243 (+82/−57) minutes (90% credible interval). The PSD has no detectable features on timescales down to 8.5 minutes」；Fazio 2018：「apparent flares are merely the highest levels within the continuous flux-density distribution ... the source has no separate flaring state」 | https://arxiv.org/abs/1806.00479 ；DOI https://doi.org/10.3847/1538-4357/aace62 ；https://pubmed.ncbi.nlm.nih.gov/32855558/ | arXiv 200（Variability Timescale and Spectral Index of Sgr A* in the Near Infrared ...）；Crossref 200；PubMed 页面 WebFetch 成功（curl 203）；2026-12-26 |

**对游戏的建议**

- `eventRate = { mode: "POISSON", calibrated: true, ratePerDayMin: 1.0, ratePerDayMax: 2.0, referenceUrl: "https://arxiv.org/abs/2307.11821" }`
  - 中点 1.5 次/天：24 h 至少一次 = 1 - e^-1.5 = 77.7%，显示 78%；下限 1.0 次/天对应 63%，上限 2.0 次/天对应 86%（仅说明，不用于界面）。
  - 敏感性：若实现方希望覆盖 5–10 mJy 亮态的 4–5 次/天口径，区间 1.0–5.0 次/天，中点 3.0，24 h = 95.0%；但该口径对应的是较低幅度的亮态起伏，主推荐仍是 1–2 次/天。
- `periodHours = 24.0`（占位，避免引擎除零），`periodKind = "NONE"`，`swingK = 0.0`（撤销 2.0e9 K 的 24 h 正弦；耀发是随机热斑事件，不是 24 h 周期温度波）。
- 目录文案「1–2 次/天」「单次约 40 分钟，无固定周期」与证据不冲突（30–50 min 在文献 30 min 至 2 h 区间内），可保留；「约 6–12 r_g 热斑轨道」是单次耀发内热斑绕行（GRAVITY 2023 摘要：周期约 1 小时），不是天气重现周期，不得写入 `periodHours`。

### 2.2 M87*（`bh_m87`）

| 论断 | 文献原文数值与口径 | 精确 URL 或 DOI | HTTP 验证（状态码 / 标题 / 日期） |
|---|---|---|---|
| 磁场极化结构跨年翻转 | EHT 新闻稿（2025-09-16）：「Between 2017 and 2021, the polarization pattern flipped direction. In 2017, the magnetic fields appeared to spiral one way; by 2018, they settled; and in 2021, they reversed, spiraling the opposite direction.」图注：「while M87*'s magnetic fields appeared to spiral one direction in 2017, they settled in 2018 and reversed direction in 2021」 | https://eventhorizontelescope.org/new-eht-images-reveal-unexpected-polarization-flips-at-m87 | WebFetch 成功取回正文（含上述原句）；curl 带 UA 返回 403（站点反爬）；2026-12-26 |
| 论文与时间尺度 | EHT Collaboration 2025，A&A 704, A91（2025-12-16），标题「Horizon-scale variability of M87* from 2017–2021 EHT observations」；观测历元为 2017、2018、2021 三年，变化尺度为年际 | DOI https://doi.org/10.1051/0004-6361/202555855 ；https://www.aanda.org/articles/aa/full_html/2025/12/aa55855-25/aa55855-25.html | Crossref 200（title / A&A / 2025-12）；A&A 页面 WebFetch 成功（页眉：A&A 704, A91 (2025)，DOI 同上；curl 直取 403）；2026-12-26 |

**对游戏的建议**

- `eventRate = { mode: "WATCH", calibrated: false, ratePerDayMin: null, ratePerDayMax: null, referenceUrl: "https://www.aanda.org/articles/aa/full_html/2025/12/aa55855-25/aa55855-25.html" }`，`probability = null`。
- 撤销 168 h（7 天）周期与 5.0e9 K 正弦：`periodHours = 24.0`（占位）、`periodKind = "NONE"`、`swingK = 0.0`。
- 结论：2017→2018→2021 的偏振方向反转是**年际**磁层/等离子体演化，不存在 7 天正弦周期；也没有任何日发生率来源。

### 2.3 磁星（`sgr_1806_20`、`sgr_j1935_2154`）

| 论断 | 文献原文数值与口径 | 精确 URL 或 DOI | HTTP 验证（状态码 / 标题 / 日期） |
|---|---|---|---|
| SGR 1806-20 2004-12-27 巨耀发 | Palmer et al. 2005（Nature 434, 1107）：「Here we report that SGR 1806-20 emitted a giant flare on 27 December 2004. The total (isotropic) flare energy is 2×10^46 erg」；「The bright, main spike lasts ~0.5 s and is followed by a tail with ~50 cycles of high-amplitude pulsations at the known rotation period of SGR 1806-20 (7.56 s).」（引文取自 NASA 托管 PDF 的检索正文片段；50 × 7.56 s ≈ 378 s） | DOI https://doi.org/10.1038/nature03525 ；https://swift.gsfc.nasa.gov/results/publist/Palmer_Nature_434_1107_2005.pdf | Crossref 200（A giant γ-ray flare from the magnetar SGR 1806–20，Nature，2005-04）；NASA 托管 PDF 200；nature.com 直取 503（反爬）；2026-12-26 |
| 同事件另一篇 | Hurley et al. 2005（Nature 434, 1098），「An exceptionally bright flare from SGR 1806–20 and the origins of short-duration γ-ray bursts」 | DOI https://doi.org/10.1038/nature03519 | Crossref 200（Nature，2005-04）；2026-12-26 |
| 巨耀发极稀有 | arXiv:2502.17652（The zoo of isolated neutron stars，2025）：「To date, only three giant flares from three different magnetars have been documented: in 1979 from SGR 0526–66, in 1998 from SGR 1900+14, and in 2004 from SGR 1806–20 ... The detection of only three such events over approximately 45 years implies these events are rare. They all commenced with a brief (~0.1–0.2 s) spike」 | https://arxiv.org/abs/2502.17652 | 200；[2502.17652] The zoo of isolated neutron stars；2026-12-26 |
| SGR J1935+2154 自转 3.24 s | Ridnaia et al. 2021（Nat Astron 5, 372–377）正文：「confirmed that SGR 1935+2154 was indeed a magnetar with a spin period P ~ 3.24 s and Pdot = 1.43×10^-11 s s^-1, implying a surface dipole magnetic field value of B ~ 2.2×10^14 G」 | https://arxiv.org/abs/2005.11178 （HTML: https://arxiv.org/html/2005.11178v2 ）；DOI https://doi.org/10.1038/s41550-020-01265-0 | arXiv 200；HTML 200 并取到上述原句；Crossref 200（Nat Astron，2021-02-18）；2026-12-26 |
| FRB 200428 关联与发生率 | 同上：「detection ... of a hard X-ray event of April 28, 2020, temporarily coincident with a bright, two-peak radio burst from the Galactic magnetar SGR 1935+2154 ... first simultaneous detection of a fast radio burst from a Galactic magnetar and its high-energy counterpart」；「implied rate (~0.04 yr^-1 magnetar^-1) ... consistent with the rate estimate of SGR 1935+2154-like radio bursts (0.007–0.04 yr^-1 magnetar^-1)」 | 同上一行 | 同上一行 |

**对游戏的建议**

- 两颗磁星均 `eventRate = { mode: "WATCH", calibrated: false, ratePerDayMin: null, ratePerDayMax: null, referenceUrl: "..." }`，`probability = null`；撤销 20%/25% 日概率与 720 h（30 天）周期。
- `periodHours = 24.0`（占位）、`periodKind = "NONE"`、`swingK = 0.0`。3.24 s 是脉冲星自转，不是天气周期；`periodKind` 枚举（ORBIT/SOLAR_DAY/PRECESSION/NONE）无自转项，映射 NONE，自转只在 `details` 文案保留。
- 量级对照（用于证伪 20–25% 日概率）：
  - FRB 类似事件 0.007–0.04 次/年/磁星 = 1.9×10^-5 至 1.1×10^-4 次/天，24 h 至少一次概率约 0.002%–0.011%；
  - 银河系磁星巨耀发：约 45 年 3 次（全银河系、全部磁星合计）≈ 0.067 次/年 ≈ 1.8×10^-4 次/天，24 h 概率约 0.018%。
  - 两者都比 20–25%/天低 3–4 个数量级，现有日概率无依据。
- 目录文案「SGR J1935+2154 自转 3.24 s」「FRB 200428 2020-04-28」有据；「提前约 8.6 秒」本轮未核验（见第 6 节）。

### 2.4 再发新星（`nova_t_coronae_borealis`、`nova_rs_ophiuchi`）

| 论断 | 文献原文数值与口径 | 精确 URL 或 DOI | HTTP 验证（状态码 / 标题 / 日期） |
|---|---|---|---|
| T CrB 约 80 年再发与不规则性 | Pei et al. 2026（MNRAS Letters 已接收，arXiv:2607.15245）：「The adopted eruption epochs (Schneider, 2024) give three effective intervals of 81.44, 78.39, and 79.75 yr (the 1217–1787 separation represents seven cycles). Using Julian years, their mean and sample standard deviation are T̄ = 79.86 yr and sT = 1.53 yr」；「Conditioning on no eruption by 2026 July 11, the three effective historical intervals give illustrative survival-conditioned probabilities of 30.2% for the rest of 2026 and 56.9% within the following year」 | https://arxiv.org/abs/2607.15245 ；https://arxiv.org/html/2607.15245v1 | arXiv 200（When will T Coronae Borealis next erupt as a nova? Constraints from recurrence, orbital phase, and accretion-state evolution，2026-07-16 提交）；HTML 200 并取到上述原句；MNRAS 出版社页 curl 403（Cloudflare）；2026-12-26 |
| T CrB 2025/2026 未爆发现状 | 同上：截至 2026-07-11 未爆发（post-1946 间隔已达 80.415 yr；AAVSO 数据跨度 2003-03-15 至 2026-07-11）；「If the renewed 2026 decline is the true pre-1946 analogue, an eruption around 2026 December remains plausible」；arXiv:2612.35597（2026-12-21 提交）仍称「a symbiotic recurrent nova expected to erupt soon」，并给出轨道周期 P_orb ≃ 227.6 d | https://arxiv.org/abs/2607.15245 ；https://arxiv.org/abs/2612.35597 | 两者均 200（[2612.35597] The orbit of the recurrent nova T Coronae Borealis as seen by Gaia and analysed with Claude，submitted 21 Dec 2026）；2026-12-26 |
| T CrB 爆发前高态 | Luna et al. 2026（A&A 已接收，arXiv:2601.16190）：「As the recurrent nova T Coronae Borealis (T CrB) approaches its next predicted thermonuclear eruption, it is currently exhibiting a "super-active state" (SAS) ... similar to the behavior recorded prior to the 1946 outburst」 | https://arxiv.org/abs/2601.16190 | 200（[2601.16190] Evolution of the recent high-accretion state of the recurrent nova T CrB ...，2026-01-22）；2026-12-26 |
| RS Oph 约 15 年再发与不规则性 | Page et al. 2022（arXiv:2205.03232，第一作者 K. L. Page）引言：「RS Oph has previously passed through nova eruption cycles approximately every 15 yr, with a range spanning 9–27 yr (see Schaefer, 2010, for a summary), having been first detected as a nova in 1898」；「the 1985 eruption followed a quiescent interval of 18 yr」（1967→1985） | https://arxiv.org/abs/2205.03232 | 200（The 2021 outburst of the recurrent nova RS Ophiuchi observed in X-rays by the Neil Gehrels Swift Observatory: a comparative study）；2026-12-26 |

**对游戏的建议**

- 两者保持 `forecastKind="EVENT"` / `mode="WATCH", calibrated=false`，`probability=null`，绝不输出精确日期或日概率。
- 复发间隔不是天气温度周期：`periodHours = 24.0`（占位）、`periodKind = "NONE"`、`swingK = 0.0`（撤销 15 年/80 年正弦温度波）。
- 目录文案建议：RS Oph「约 15 年（历史间隔 9–27 年，不规则）」；T CrB「平均约 79.9 年（历史间隔 78.4–81.4 年，标准差 1.5 年）；截至 2026-07 未爆发」。`pill` 中「周期约 15 年」「周期约 80 年」建议改为「再发间隔约 15 年」「再发间隔约 80 年」以免被当成周期。
- 若需要给轨道字段：T CrB `P_orb ≈ 227.6 d`（arXiv:2612.35597，200）；RS Oph 轨道约 455 d（本轮未单独核验，见第 6 节）。

### 2.5 周期核验（真实轨道 / 太阳日 / 进动）

| 对象 id | 论断与文献原文数值 | 精确 URL 或 DOI | HTTP 验证（状态码 / 标题 / 日期） | 建议 `periodHours` 与 `periodKind` |
|---|---|---|---|---|
| `bh_ss433` | 轨道 13.08 d 与进动 162.375±0.011 d 分离。Fuchs, Koch Miramond & Abraham 2006（arXiv:astro-ph/0512190）：「P_orb = 13.08 d, P_prec = 162.375 ± 0.011 d, velocity of the ejections v = 0.2647 ± 0.0008 c, inclination i = 78.05° ± 0.5°」 | https://arxiv.org/abs/astro-ph/0512190 | 200（SS 433 : a phenomenon imitating a Wolf-Rayet star）；2026-12-26 | `periodHours = 3897.6`（162.4 d，进动），`periodKind = "PRECESSION"`；`orbitPeriodHours = 313.92`（13.08 d）；`precessionPeriodHours = 3897.6` |
| `bh_v404_cyg` | 轨道 6.473±0.001 d（Casares, Charles & Naylor 1992, Nature 355, 614）；后续精化 6.4714±0.0001 d。arXiv:2304.12894 引述：「The binary has an orbital period of P = 6.473 ± 0.001 d (Casares et al. 1992)」 | DOI https://doi.org/10.1038/355614a0 ；https://arxiv.org/abs/2304.12894 | Crossref 200（A 6.5-day periodicity in the recurrent nova V404 Cygni implying the presence of a black hole，Nature，1992-02）；arXiv 200（An evolutionary model for the V404 Cyg system）；2026-12-26 | `periodHours = 155.35`（6.473 d），`periodKind = "ORBIT"`（现 156.0 偏 0.42%） |
| `bh_cyg_x1` | 轨道 5.599829±0.000016 d。Brocksopp et al. 1999（arXiv:astro-ph/9812077）：「We calculate the orbital period to be P_orb,sp = 5.599829 ± 0.000016」 | https://arxiv.org/abs/astro-ph/9812077 | 200（An Improved Orbital Ephemeris for Cygnus X-1）；2026-12-26 | `periodHours = 134.40`（5.599829 d），`periodKind = "ORBIT"`（现 134.4 正确） |
| `io` | 轨道 1.769138 d。NASA NSSDC Jovian Satellite Fact Sheet（Orbital parameters 表）：Io (I) 半长轴 421.8（10^3 km）/ 5.91（木星半径）/ 轨道周期 1.769138 d / 自转 S（同步） | https://nssdc.gsfc.nasa.gov/planetary/factsheet/joviansatfact.html | 200（Jovian Satellite Fact Sheet）；2026-12-26 | `periodHours = 42.46`（1.769138 d），`periodKind = "ORBIT"`（现 42.46 正确） |
| `titan` | 轨道/太阳日 15.945421 d。NASA NSSDC Saturnian Satellite Fact Sheet（Orbital parameters 表）：Titan (SVI) 1,221.87（10^3 km）/ 20.273（土星半径）/ 轨道周期 15.945421 d / 自转 S（同步）；NASA Science Titan Facts：「Titan takes 15 days and 22 hours to complete a full orbit of Saturn. Titan is also tidally locked in synchronous rotation with Saturn」 | https://nssdc.gsfc.nasa.gov/planetary/factsheet/saturniansatfact.html ；https://science.nasa.gov/saturn/moons/titan/facts/ | 均 200（Saturnian Satellite Fact Sheet；Titan: Facts）；2026-12-26 | `periodHours = 382.69`（15.945421 d），`periodKind = "SOLAR_DAY"`（潮汐锁定，太阳日与公转周期相同；现 382.68 正确） |
| `enceladus` | 轨道 1.370218 d。NASA NSSDC Saturnian Satellite Fact Sheet：Enceladus (SII) 238.02 / 3.9494 / 1.370218 | 同上 | 200；2026-12-26 | `periodHours = 32.89`，`periodKind = "ORBIT"`（现 32.88） |
| `europa` | 轨道 3.551181 d。NASA NSSDC Jovian Satellite Fact Sheet：Europa (II) 671.1 / 9.40 / 3.551181 | 同上 | 200；2026-12-26 | `periodHours = 85.23`，`periodKind = "ORBIT"`（现 85.2） |
| `triton` | 轨道 5.876854 d（逆行）。NASA NSSDC Neptunian Satellite Fact Sheet：Triton (NI) 354.76 / 14.328 / 5.876854R | https://nssdc.gsfc.nasa.gov/planetary/factsheet/neptuniansatfact.html | 200（Neptunian Satellite Fact Sheet）；2026-12-26 | `periodHours = 141.04`，`periodKind = "ORBIT"`（现 141.0） |
| `kelt_9b` | 轨道 1.4811235±0.0000011 d。NASA Exoplanet Archive pscomppars TAP 查询返回：`"KELT-9 b",1.48112350000,0.00000110000,-0.00000110000` | https://exoplanetarchive.ipac.caltech.edu/TAP/sync?query=select+pl_name,pl_orbper,pl_orbpererr1,pl_orbpererr2+from+pscomppars+where+pl_name+like+%27KELT-9%25%27&format=csv | 200（CSV 返回 1.4811235 d）；2026-12-26 | `periodHours = 35.547`（1.4811235 d × 24），`periodKind = "ORBIT"`（现 35.544 差 0.008%，建议改 35.547） |
| `wasp_76b` | 轨道 1.80988198 d（NASA Exoplanet Archive pscomppars） | 同上 TAP（`pl_name in ('WASP-76 b','55 Cnc e','KELT-9 b')`） | 200（"WASP-76 b",1.80988198000）；2026-12-26 | `periodHours = 43.44`，`periodKind = "ORBIT"`（现 43.2 偏 0.55%） |
| `cancri_55_e` | 轨道 0.7365474 d（NASA Exoplanet Archive pscomppars） | 同上 TAP | 200（"55 Cnc e",0.73654740000）；2026-12-26 | `periodHours = 17.68`，`periodKind = "ORBIT"`（现 17.67） |
| `bh_grs1915` | 轨道 33.85±0.16 d。Steeghs et al. 2013（arXiv:1304.1808）：「a refined orbital period of P = 33.85 ± 0.16 d」 | https://arxiv.org/abs/1304.1808 | 200（The not-so-massive black hole in the microquasar GRS1915+105）；2026-12-26 | `periodHours = 812.4`（33.85 d），`periodKind = "ORBIT"`；现 913 h（38.0 d）无来源，应替换 |
| `ceres` | 自转 9.074170±0.000001 h。Russell et al. 2016（Science 353, 1008）：「Ceres rotates ... with a period of 9.074170 ± 0.000001 hours」 | DOI https://doi.org/10.1126/science.aaf4219 ；https://faculty.epss.ucla.edu/~ctrussell/russell_bib.html/papers/1008.full.pdf | Crossref 200（Dawn arrives at Ceres: Exploration of a small, volatile-rich world，Science，2016-09-02）；PDF WebFetch 成功并取到原句；2026-12-26 | `periodHours = 9.07`，`periodKind = "SOLAR_DAY"`（现 9.07 正确） |
| `crab_nebula` / `crab_pulsar` | 脉冲星自转 33 ms（Chandra）：「At its center is a super-dense neutron star, rotating once every 33 milliseconds ... a pulsar」 | https://chandra.harvard.edu/blog/node/643 | 200（Observatories Combine to Crack Open the Crab Nebula，Chandra Blog）；2026-12-26 | 自转不是天气周期：`periodHours = 24.0`（占位），`periodKind = "NONE"`；33 ms 只写 `details` 文案 |

说明：NASA NSSDC 卫星 Fact Sheet 的 Orbital parameters 表列依次为 半长轴（10^3 km）、半长轴（行星半径）、轨道周期（days）、自转周期（days；S 表示同步自转，R 表示逆行）、倾角、偏心率；上表数值取「轨道周期（days）」列。

### 2.6 火星全球尘暴频率口径（供回测区间检查）

| 口径 | 文献原文 | 精确 URL | HTTP 验证（状态码 / 标题 / 日期） |
|---|---|---|---|
| 平均 3 火星年 | NASA「The Fact and Fiction of Martian Dust Storms」引 Goddard 的 Michael Smith：「Once every three Mars years (about 5 ½ Earth years), on average, normal storms grow into planet-encircling dust storms, and we usually call those 'global dust storms' to distinguish them」 | https://www.nasa.gov/solar-system/the-fact-and-fiction-of-martian-dust-storms/ | 200；The Fact and Fiction of Martian Dust Storms - NASA；2026-12-26 |
| 平均 3 火星年（另一 NASA 页） | NASA Astrobiology「Forecasting Martian Dust Storms」：「global dust storms occur roughly every five and a half years (every three martian years)」 | https://astrobiology.nasa.gov/news/forecasting-martian-dust-storms/ | 200；Forecasting Martian Dust Storms；2026-12-26 |
| 3–4 火星年 = 6–8 地球年 | NASA Science Earth Observatory「Dusty Differences Between Mars and Earth」：「These massive, planetary-scale storms seem to occur about every three to four Mars years (six to eight Earth years)」 | https://science.nasa.gov/earth/earth-observatory/dusty-differences-between-mars-and-earth-149926/ | 200；页面正文含上述原句；2026-12-26 |

换算关系：1 火星年 = 687 地球日 = 1.8809 地球年（2 火星年 = 3.76 地球年）。故：

- 「约 3 火星年」= 3 × 1.8809 ≈ 5.64 地球年（NASA 口语写作「约 5 ½ 地球年」）；
- 「3–4 火星年」= 5.64–7.52 地球年（NASA 口语写作「6–8 地球年」）；
- 与 C12 回测口径「约 5.5–8.0 地球年」一致；建议回测同时接受 5.5–8.0 年区间，并注明年际差异大、是随机过程（NASA 原文「for reasons scientists cannot yet explain」）。

### 2.7 既有 `docs/04` 与 `data/sources_manifest.csv` 来源核对

| source_id（manifest） | 题录与 DOI | 核对结果（2026-12-26） |
|---|---|---|
| `montabone_2015_dust` | Montabone et al. 2015，「Eight-year climatology of dust optical depth on Mars」，Icarus 251，DOI 10.1016/j.icarus.2014.12.034；预印本 arXiv:1409.4841 | Crossref API 200（title / Icarus / 2015-05）；arXiv abs 200（Eight-year Climatology of Dust Optical Depth on Mars）；本地归档 `data/raw/papers/mars_dust_climatology_2014.html`（338,573 bytes）存在，与 manifest 一致；DOI 跳转 Elsevier linkinghub 200。注：`docs/04` 第 7 节参考来源清单本身未列出该 URL，登记在 `data/sources_manifest.csv` |
| `meda_munguira_2024` | Munguira et al. 2024，「One Martian Year of Near-Surface Temperatures at Jezero From MEDA Measurements on Mars2020/Perseverance」，JGR Planets，DOI 10.1029/2024JE008385 | Crossref API 200（title / JGR Planets / 2024-07）；Wiley 页面带 UA 直取 403（Cloudflare 反爬），DOI 元数据已核验。注：`docs/04` 第 7 节参考来源清单未列出该 URL，登记在 `data/sources_manifest.csv` |
| `nasa_exoplanet_archive`（manifest 既有） | 系外行星轨道周期：KELT-9 b 1.4811235 d、WASP-76 b 1.809882 d、55 Cnc e 0.7365474 d | TAP 同步查询 200，见 2.5 表 |

未新造论文：以上两条均为 manifest 已登记来源，本轮只做 DOI/元数据/归档核对。

### 2.8 其余特殊对象（无发生率来源，应 WATCH/null 或保持确定性）

以下对象在 `build_special_catalog.py` 中带假周期或概率，但未找到任何可核验的发生率来源；按要求不硬凑数值：

| 对象 id | 现有配置问题 | 证据状态 | 建议 |
|---|---|---|---|
| `quasar_3c273` | `PROBABILITY 30`、period 2160 h、swing 2.0e4 K | 无发生率来源；2160 h 无来源 | `WATCH`，`probability=null`，`periodKind="NONE"`，`periodHours=24.0`（占位），`swingK=0.0` |
| `sn1987a`、`cas_a`、`tycho_snr`、`sn1006`、`kepler_snr` | period 8760 h（1 年假周期）、swing 2.0e6–3.0e6 K | 遗迹激波无周期温度波来源；无发生率来源 | `periodKind="NONE"`，`periodHours=24.0`（占位），`swingK=0.0`；`probabilityBase=0` 保持无概率 |
| `crab_nebula`、`crab_pulsar` | period 24 h、swing 1000 / 2.0e5 K | 脉冲星自转 33 ms（见 2.5）；24 h 与 1 年都不是物理周期 | `periodKind="NONE"`，`periodHours=24.0`（占位），`swingK=0.0`；33 ms 只写 `details` |
| `milky_way` | period 8760 h、swing 2.0e5 K | 无周期与发生率来源 | `WATCH`，`periodKind="NONE"`，`periodHours=24.0`（占位），`swingK=0.0` |
| `star_betelgeuse` | period 9600 h（400 d 脉动）、swing 150 K，`DETERMINISTIC` | 脉动周期不是轨道/自转/进动，本轮未复核文献值 | 保留 9600 h 与 swing 150 K；`periodKind="NONE"`（枚举无 PULSATION，可在实现时扩展）；无概率 |
| `star_eta_carinae` | period 48550 h（5.538 年）、swing 3000 K，`DETERMINISTIC` | 双星轨道周期约 5.54 年；本轮未单独复核 | 保留，`periodKind="ORBIT"`；无概率 |
| 太阳黑子 / 日冕 / 核心 | 不在 `catalog_special_v11.json` 的 30 个对象内 | 属主目录对象，非本批特殊目录范围 | 本笔记不涉及；若主目录有概率字段，另按同一「无来源即隐藏」原则处理 |

## 3. 汇总

### 3.1 可校准 POISSON 白名单

| 对象 id | mode | calibrated | ratePerDayMin | ratePerDayMax | 中点速率 | 24 h 至少一次概率 | referenceUrl |
|---|---|---|---|---|---|---|---|
| `bh_sgr_a` | POISSON | true | 1.0 | 2.0 | 1.5 /天 | 1 - e^-1.5 = 77.7%（显示 78%） | https://arxiv.org/abs/2307.11821 |

敏感性（不进入主配置）：若采用 5–10 mJy 亮态 4–5 次/天口径，区间 1.0–5.0 /天，中点 3.0，24 h 概率 95.0%。

### 3.2 WATCH 列表（`mode="WATCH", calibrated=false, probability=null`）

`bh_m87`、`quasar_3c273`、`sgr_1806_20`、`sgr_j1935_2154`、`nova_rs_ophiuchi`、`nova_t_coronae_borealis`、`sn1987a`、`crab_nebula`、`cas_a`、`tycho_snr`、`sn1006`、`kepler_snr`、`crab_pulsar`、`milky_way`（共 14 个；其中 4 个原本带 `probabilityBase` 20–34，即 M87* 34、3C 273 30、SGR 1806-20 25、SGR J1935+2154 20；另 10 个原本就是 `probabilityBase=0`）。

保持 `DETERMINISTIC`、无概率的 15 个：`bh_cyg_x1`、`bh_ss433`、`star_betelgeuse`、`star_eta_carinae`、`titan`、`io`、`enceladus`、`wasp_76b`、`cancri_55_e`、`bh_grs1915`、`bh_v404_cyg`、`triton`、`europa`、`ceres`、`kelt_9b`。合计：POISSON 1 + WATCH 14 + DETERMINISTIC 15 = 30。

### 3.3 周期字段映射表（30 个对象）

| 对象 id | 现 `periodHours` | 建议 `periodHours` | `periodKind` | 附加字段（建议） | 依据值（文献） |
|---|---|---|---|---|---|
| `bh_sgr_a` | 24.0 | 24.0（占位） | NONE | - | 无天气周期；耀发随机 |
| `bh_m87` | 168.0 | 24.0（占位） | NONE | - | 年际偏振变化，非 7 d |
| `bh_cyg_x1` | 134.4 | 134.40 | ORBIT | - | 5.599829 d |
| `bh_ss433` | 3897.6 | 3897.6 | PRECESSION | `orbitPeriodHours=313.92`、`precessionPeriodHours=3897.6` | 轨道 13.08 d；进动 162.4 d（162.375±0.011 d） |
| `quasar_3c273` | 2160.0 | 24.0（占位） | NONE | - | 无来源 |
| `star_betelgeuse` | 9600.0 | 9600.0 | NONE | - | 脉动约 400 d（本轮未复核） |
| `star_eta_carinae` | 48550.0 | 48550.0 | ORBIT | - | 5.54 年（本轮未复核） |
| `sn1987a` | 8760.0 | 24.0（占位） | NONE | - | 无来源 |
| `crab_nebula` | 24.0 | 24.0（占位） | NONE | - | 自转 33 ms 不入周期 |
| `cas_a` | 8760.0 | 24.0（占位） | NONE | - | 无来源 |
| `tycho_snr` | 8760.0 | 24.0（占位） | NONE | - | 无来源 |
| `sgr_1806_20` | 720.0 | 24.0（占位） | NONE | - | 自转 7.56 s 不入周期 |
| `sgr_j1935_2154` | 720.0 | 24.0（占位） | NONE | - | 自转 3.24 s 不入周期 |
| `titan` | 382.68 | 382.69 | SOLAR_DAY | - | 15.945421 d |
| `io` | 42.46 | 42.46 | ORBIT | - | 1.769138 d |
| `enceladus` | 32.88 | 32.89 | ORBIT | - | 1.370218 d |
| `wasp_76b` | 43.2 | 43.44 | ORBIT | - | 1.809882 d |
| `cancri_55_e` | 17.67 | 17.68 | ORBIT | - | 0.7365474 d |
| `bh_grs1915` | 913.0 | 812.4 | ORBIT | - | 33.85±0.16 d |
| `bh_v404_cyg` | 156.0 | 155.35 | ORBIT | - | 6.473±0.001 d |
| `nova_rs_ophiuchi` | 131490.0 | 24.0（占位） | NONE | - | 再发间隔约 15 年（9–27 年），非天气周期 |
| `nova_t_coronae_borealis` | 700800.0 | 24.0（占位） | NONE | - | 再发间隔均值 79.86 年（sd 1.53 年），非天气周期 |
| `sn1006` | 8760.0 | 24.0（占位） | NONE | - | 无来源 |
| `kepler_snr` | 8760.0 | 24.0（占位） | NONE | - | 无来源 |
| `crab_pulsar` | 24.0 | 24.0（占位） | NONE | - | 自转 33 ms 不入周期 |
| `triton` | 141.0 | 141.04 | ORBIT | - | 5.876854 d |
| `europa` | 85.2 | 85.23 | ORBIT | - | 3.551181 d |
| `ceres` | 9.07 | 9.07 | SOLAR_DAY | - | 9.074170 h |
| `kelt_9b` | 35.544 | 35.547 | ORBIT | - | 1.4811235 d |
| `milky_way` | 8760.0 | 24.0（占位） | NONE | - | 无来源 |

说明：`periodHours = 24.0` 的占位仅用于避免 `hours / periodHours` 除零与 `minOf(1.0, 24.0 / periodHours)` 计算；因 `swingK = 0.0`，曲线为常数基准线。实现方若用 `periodKind == "NONE"` 分支直接跳过正弦计算更干净，但占位值仍应非零。

### 3.4 `swingK` 去伪建议

- 设为 `0.0`：`bh_sgr_a`、`bh_m87`、`quasar_3c273`、`sgr_1806_20`、`sgr_j1935_2154`、`nova_rs_ophiuchi`、`nova_t_coronae_borealis`、`sn1987a`、`crab_nebula`、`cas_a`、`tycho_snr`、`sn1006`、`kepler_snr`、`crab_pulsar`、`milky_way`（15 个）。
- 保留现有有物理依据的小幅值：`bh_cyg_x1` 2.0e6、`bh_ss433` 5.0e6、`bh_v404_cyg` 3.0e6、`bh_grs1915` 3.0e6（建议同步改为 33.85 d 轨道相位；如认为 X 射线类态变化非周期，可降为 0）、`star_betelgeuse` 150、`star_eta_carinae` 3000、`titan` 3.0、`io` 15.0、`enceladus` 12.0、`wasp_76b` 450、`cancri_55_e` 430、`triton` 8.0、`europa` 18.0、`ceres` 25.0、`kelt_9b` 800。

## 4. 待写入 `data/sources_manifest.csv` 的新来源清单

| source_id | title | publisher | url | notes |
|---|---|---|---|---|
| `gravity2023_sgr_a_flares` | Polarimetry and Astrometry of NIR Flares as Event Horizon Scale, Dynamical Probes for the Mass of Sgr A* (arXiv:2307.11821) | GRAVITY Collaboration / arXiv | https://arxiv.org/abs/2307.11821 | Sgr A* 宁静态 10 倍亮耀发 1–2 次/天；Poisson 速率 1.0–2.0 /天依据 |
| `fazio2018_sgr_a_flares` | Multiwavelength Light Curves of Two Remarkable Sagittarius A* Flares (ApJ 864, 58; DOI 10.3847/1538-4357/aad4a2) | AAS / IOP / arXiv | https://arxiv.org/abs/1807.07599 | 5–10 mJy 亮态约 4–5 次/天，持续 0.5–2 h；无独立耀发态 |
| `vonfellenberg2023_sgr_a` | General relativistic effects and the near-infrared and X-ray variability of Sgr A* I (A&A 669, L17; DOI 10.1051/0004-6361/202245575) | ESO / A&A / arXiv | https://arxiv.org/abs/2301.02558 | 耀发指数响应 τ≈15 min；特征时标数十分钟 |
| `matsumoto2020_sgr_a_hotspot` | The origin of hotspots around Sgr A*: orbital or pattern motion? (MNRAS 497, 2385; DOI 10.1093/mnras/staa2095) | Oxford / MNRAS / arXiv | https://arxiv.org/abs/2004.13029 | 2018-07-22 耀发持续约 30 min |
| `witzel2018_sgr_a_variability` | Variability Timescale and Spectral Index of Sgr A* in the Near Infrared (ApJ 863, 15; DOI 10.3847/1538-4357/aace62) | AAS / IOP / arXiv | https://arxiv.org/abs/1806.00479 | 相干时标 243 (+82/−57) min；PSD 低至 8.5 min 无可检测周期特征 |
| `eht2025_m87_press` | New EHT Images Reveal Unexpected Polarization Flips at M87* | Event Horizon Telescope Collaboration | https://eventhorizontelescope.org/new-eht-images-reveal-unexpected-polarization-flips-at-m87 | 2017 单向螺旋、2018 趋稳、2021 反向；证伪 7 天周期 |
| `eht2025_m87_aa` | Horizon-scale variability of M87* from 2017–2021 EHT observations (A&A 704, A91; DOI 10.1051/0004-6361/202555855) | EHT Collaboration / EDP Sciences | https://doi.org/10.1051/0004-6361/202555855 | 2017/2018/2021 多历元偏振；年际演化尺度 |
| `palmer2005_sgr1806_giant_flare` | A giant γ-ray flare from the magnetar SGR 1806–20 (Nature 434, 1107; DOI 10.1038/nature03525) | Nature / NASA Swift 托管 PDF | https://swift.gsfc.nasa.gov/results/publist/Palmer_Nature_434_1107_2005.pdf | 2004-12-27 巨耀发；主尖峰约 0.5 s；尾巴约 50 个 7.56 s 脉冲周期 |
| `hurley2005_sgr1806_giant_flare` | An exceptionally bright flare from SGR 1806–20 and the origins of short-duration γ-ray bursts (Nature 434, 1098; DOI 10.1038/nature03519) | Nature | https://doi.org/10.1038/nature03519 | 同事件另一篇；Nature 页面反爬，经 Crossref 核验 |
| `neutron_star_zoo_2025` | The zoo of isolated neutron stars (arXiv:2502.17652) | arXiv | https://arxiv.org/abs/2502.17652 | 约 45 年仅 3 次银河系巨耀发（1979/1998/2004）；初始尖峰 0.1–0.2 s |
| `ridnaia2021_frb200428` | A peculiar hard X-ray counterpart of a Galactic fast radio burst (Nat Astron 5, 372; DOI 10.1038/s41550-020-01265-0) | Nature Astronomy / arXiv | https://arxiv.org/abs/2005.11178 | SGR J1935+2154 P≈3.24 s；FRB 200428 对应 2020-04-28；FRB 类似事件 0.007–0.04 /年/磁星 |
| `pei2026_tcrb_recurrence` | When will T Coronae Borealis next erupt as a nova? Constraints from recurrence, orbital phase, and accretion-state evolution (arXiv:2607.15245) | MNRAS Letters / arXiv | https://arxiv.org/abs/2607.15245 | 再发间隔 81.44/78.39/79.75 年，均值 79.86 年，sd 1.53 年；截至 2026-07-11 未爆发 |
| `luna2026_tcrb_accretion` | Evolution of the recent high-accretion state of the recurrent nova T CrB (arXiv:2601.16190) | A&A / arXiv | https://arxiv.org/abs/2601.16190 | 2025 年前后 T CrB 处于超活跃态；爆发前吸积变化 |
| `tcrb_orbit_gaia2026` | The orbit of the recurrent nova T Coronae Borealis as seen by Gaia (arXiv:2612.35597) | arXiv | https://arxiv.org/abs/2612.35597 | 2026-12-21 仍称 expected to erupt soon；P_orb≈227.6 d |
| `page2022_rs_oph` | The 2021 outburst of the recurrent nova RS Ophiuchi observed in X-rays by the Neil Gehrels Swift Observatory: a comparative study (arXiv:2205.03232) | MNRAS / arXiv | https://arxiv.org/abs/2205.03232 | Page et al. 2022；RS Oph 约每 15 年再发，范围 9–27 年；1985 前间隔 18 年 |
| `fuchs2006_ss433` | SS 433: a phenomenon imitating a Wolf-Rayet star (arXiv:astro-ph/0512190) | arXiv | https://arxiv.org/abs/astro-ph/0512190 | Fuchs, Koch Miramond & Abraham 2006；P_orb=13.08 d；P_prec=162.375±0.011 d |
| `casares1992_v404` | A 6.5-day periodicity in the recurrent nova V404 Cygni implying the presence of a black hole (Nature 355, 614; DOI 10.1038/355614a0) | Nature | https://doi.org/10.1038/355614a0 | V404 Cyg 轨道 6.473±0.001 d；经 Crossref 核验 |
| `brocksopp1999_cygx1` | An Improved Orbital Ephemeris for Cygnus X-1 (arXiv:astro-ph/9812077) | arXiv | https://arxiv.org/abs/astro-ph/9812077 | Cyg X-1 轨道 5.599829±0.000016 d |
| `steeghs2013_grs1915` | The not-so-massive black hole in the microquasar GRS1915+105 (arXiv:1304.1808) | ApJ / arXiv | https://arxiv.org/abs/1304.1808 | GRS 1915+105 轨道 33.85±0.16 d |
| `nssdc_joviansat` | Jovian Satellite Fact Sheet | NASA NSSDC | https://nssdc.gsfc.nasa.gov/planetary/factsheet/joviansatfact.html | Io 1.769138 d；Europa 3.551181 d |
| `nssdc_saturniansat` | Saturnian Satellite Fact Sheet | NASA NSSDC | https://nssdc.gsfc.nasa.gov/planetary/factsheet/saturniansatfact.html | Titan 15.945421 d；Enceladus 1.370218 d |
| `nssdc_neptuniansat` | Neptunian Satellite Fact Sheet | NASA NSSDC | https://nssdc.gsfc.nasa.gov/planetary/factsheet/neptuniansatfact.html | Triton 5.876854 d（逆行） |
| `nasa_titan_facts` | Titan: Facts | NASA Science | https://science.nasa.gov/saturn/moons/titan/facts/ | Titan 公转 15 天 22 小时；潮汐锁定同步自转 |
| `nasa_exoplanet_tap_orbper` | NASA Exoplanet Archive pscomppars TAP 查询（KELT-9 b / WASP-76 b / 55 Cnc e 轨道周期） | NASA / Caltech IPAC | https://exoplanetarchive.ipac.caltech.edu/TAP/sync?query=select+pl_name,pl_orbper+from+pscomppars+where+pl_name+in+(%27WASP-76+b%27,%2755+Cnc+e%27,%27KELT-9+b%27)&format=csv | KELT-9 b 1.4811235 d；WASP-76 b 1.809882 d；55 Cnc e 0.7365474 d |
| `chandra_crab_pulsar` | Observatories Combine to Crack Open the Crab Nebula | NASA Chandra X-ray Observatory | https://chandra.harvard.edu/blog/node/643 | Crab 脉冲星自转 33 ms |
| `russell2016_ceres` | Dawn arrives at Ceres: Exploration of a small, volatile-rich world (Science 353, 1008; DOI 10.1126/science.aaf4219) | Science / AAAS | https://doi.org/10.1126/science.aaf4219 | Ceres 自转 9.074170±0.000001 h；PDF 副本 https://faculty.epss.ucla.edu/~ctrussell/russell_bib.html/papers/1008.full.pdf |
| `nasa_mars_dust_fact_fiction` | The Fact and Fiction of Martian Dust Storms | NASA | https://www.nasa.gov/solar-system/the-fact-and-fiction-of-martian-dust-storms/ | 「Once every three Mars years (about 5 ½ Earth years), on average」 |
| `nasa_astrobiology_mars_dust` | Forecasting Martian Dust Storms | NASA Astrobiology | https://astrobiology.nasa.gov/news/forecasting-martian-dust-storms/ | 「roughly every five and a half years (every three martian years)」 |
| `nasa_earthobs_dusty_differences` | Dusty Differences Between Mars and Earth | NASA Science Earth Observatory | https://science.nasa.gov/earth/earth-observatory/dusty-differences-between-mars-and-earth-149926/ | 「every three to four Mars years (six to eight Earth years)」 |

## 5. 核验失败或受限链接记录（不进入正式证据字段）

| URL | 现象（2026-12-26） | 处理 |
|---|---|---|
| https://www.nature.com/articles/nature03525 | curl 带 UA 返回 503（Springer Nature 反爬） | 改用 Crossref API（200）与 NASA Swift 托管 PDF（200）核验，DOI 题录已确认 |
| https://www.aanda.org/articles/aa/full_html/2025/12/aa55855-25/aa55855-25.html | curl 带 UA 返回 403；WebFetch 成功取回页眉与标题 | 记录 WebFetch 成功；DOI 经 Crossref 200 复核 |
| https://www.aanda.org/articles/aa/full_html/2023/01/aa45575-22/aa45575-22.html | curl 带 UA 返回 403；WebFetch 成功取回页眉（A&A 669, L17） | 记录 WebFetch 成功；摘要引文改引 arXiv:2301.02558（200） |
| https://academic.oup.com/mnras/article/550/4/stag1361/8739796 | curl 返回 403（Cloudflare 挑战页） | 改用 arXiv:2607.15245（200，MNRAS Letters 已接收） |
| https://www.aanda.org/articles/aa/full_html/2026/02/aa57346-25/aa57346-25.html | curl 返回 403 | 改用 arXiv:2512.19218（200）与 arXiv:2601.16190（200） |
| https://agupubs.onlinelibrary.wiley.com/doi/full/10.1029/2024JE008385 与 https://doi.org/10.1029/2024JE008385 | curl / Invoke-WebRequest 均 403 | DOI 元数据经 Crossref API 200 核验（题录正确） |
| https://eventhorizontelescope.org/new-eht-images-reveal-unexpected-polarization-flips-at-m87 | curl 返回 403；WebFetch 成功取回全文 | 记录 WebFetch 成功；论文 DOI 经 Crossref 200 复核 |
| https://pubmed.ncbi.nlm.nih.gov/32855558/ | curl 返回 203（非 200）；WebFetch 成功取回题录与摘要 | 记录 WebFetch 成功；改引 arXiv:1806.00479（200）与 DOI Crossref 200 |
| https://www.istina.msu.ru/...（SS 433 章动 6.28 d 的 MNRAS 2009 副本） | 本轮未请求 | 不引用，见第 6 节 |

## 6. 本轮未复核的既有陈述（不得作为校准依据）

- SGR J1935+2154 的「提前约 8.6 秒 X 射线暴」：本轮只核验到 Ridnaia et al. 2021 的「temporarily coincident」「two peaks of the double-peaked X-ray burst coincide in time with the radio peaks」；8.6 s 提前量来自其他论文（Insight-HXMT），未核验。
- SGR 1806-20 巨耀发「380 秒」：Palmer 2005 原文为「main spike ~0.5 s，尾巴约 50 个 7.56 s 脉冲周期」，50 × 7.56 s ≈ 378 s 为推算值，不是原文直接给出的 380 s。
- SS 433 章动 6.28 天：仅见二手检索片段，未核验一手页面。
- Eta Carinae 5.54 年、Betelgeuse 400 天与约 6 年次周期：沿用目录既有值，本轮未复核。
- RS Oph 轨道周期约 455 天：仅见二手检索片段，未核验一手页面。
- 3C 273 的 2160 h 周期与 30% 日概率：无来源，按 WATCH 处理。
- `SpecialWeatherEngine.kt` 中 55 Cnc e 的 `baseTempK=2240`、`swingK=430` 与 `build_special_catalog.py` 的 1900 K / 350 K 不一致；属既有实现差异，不属本批证据范围，仅记录。
- `SpecialWeatherEngine.kt` 中 M87* 的 pill「磁场 4 年翻转」与 `build_special_catalog.py` 的「磁场 定期翻转」不一致；证据支持的是「2017→2018 趋稳→2021 反向」，建议实现批统一为「磁场 偏振反转」或同类不含周期暗示的文案。
