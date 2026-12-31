#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""生成硬科幻特殊天体目录 catalog_special_v11.json（56 个长期观测对象）。
运行：python scripts/build_special_catalog.py
所有温度以 K 记录；运行期由 SpecialWeatherEngine 按当前时间重算。"""
import io, json, math, datetime, os

OUT = "core/data/src/main/assets/offline/catalog_special_v11.json"

def fmt(n):
    return int(n) if float(n).is_integer() else round(float(n), 2)

# id, parentBodyId, parentZh, parentEn, nameZh, nameEn, bodyType, landable, metricLabel, tempKind, category, pattern, baseK, swingK, periodH, phase, kind, probBase, wind, pill, pillKind, aliases, tags, sceneKind, colors, description
OBJECTS = [
    ("bh_sgr_a","sgr_a","人马座","Sagittarius","A*","Sagittarius A*","BLACK_HOLE",False,"吸积流电子温度","ACCRETION_PLASMA","BLACK_HOLE","FLARE",1.0e10,0.0,24.0,0.12,"PROBABILITY",0,"相对论风 1000 km/s","耀发 1–2 次/天","RADIATION",
     ["人马座A*","Sgr A*","银心黑洞","银河系中心黑洞"],["黑洞","银河系","耀发","射电源"],"BLACK_HOLE",("#0E0A12","#3A1A12","#120A0A","#100C14","#050407"),
     [("温度基准","吸积流电子温度","光子环外缘观测面；10^9–10^10 K"),("观测层","光子环外缘","约 6–12 r_g 热斑轨道"),("耀发节奏","1–2 次/天","单次约 40 分钟，无固定周期"),("历史","长期发现","GRAVITY 2018、EHT 2022、JWST 2024")]),
    ("bh_m87","m87","室女座","Virgo","M87*","M87*","BLACK_HOLE",False,"吸积流电子温度","ACCRETION_PLASMA","BLACK_HOLE","FLARE",2.0e10,0.0,24.0,0.35,"PROBABILITY",0,"喷流 0.99c","磁场 偏振反转","RADIATION",
     ["室女座A*","M87 黑洞","室女A黑洞"],["黑洞","喷流","磁场","EHT"],"BLACK_HOLE",("#0B0A14","#2B1A2E","#120C14","#0D0A14","#050408"),
     [("温度基准","吸积流电子温度","10^9–10^11 K；事件视界外缘"),("观测层","事件视界外缘","环直径 42 μas，喷流基部"),("磁场","偏振方向反转","2017 单向螺旋，2018 趋稳，2021 反向"),("历史","长期发现喷流","EHT 2019 首图、2025 多历元")]),
    ("bh_cyg_x1","cygnus_x1","天鹅座","Cygnus","X-1","Cygnus X-1","BLACK_HOLE",False,"吸积盘内缘温度","ACCRETION_PLASMA","BLACK_HOLE","XRAY_BINARY",1.0e7,2.0e6,134.4,0.20,"DETERMINISTIC",40,"伴星风 1500 km/s","X 射线 双星","RADIATION",
     ["天鹅座X-1","Cyg X-1","Cyg X-1"],["黑洞","X射线双星","吸积盘"],"BLACK_HOLE",("#0A0C18","#1D2240","#0C0D18","#0B0D1A","#05060C"),
     [("温度基准","吸积盘内缘约 10^7 K","X 射线吸积盘"),("轨道","5.6 天","伴星 HDE 226868，40.6 M☉"),("黑洞","21.2 M☉","高自旋 a* ≥ 0.95"),("历史","长期发现","2021 Science 精确测量")]),
    ("bh_ss433","ss433","天鹰座","Aquila","SS 433","SS 433","BLACK_HOLE",False,"喷流等离子体温度","ACCRETION_PLASMA","BLACK_HOLE","JET",2.0e7,5.0e6,3897.6,0.42,"DETERMINISTIC",0,"喷流 0.26c","进动 162.4 天","WIND",
     ["SS433","W50 中心"],["黑洞","微类星体","喷流","进动"],"BLACK_HOLE",("#0A1014","#13303A","#0A1518","#081014","#04080A"),
     [("温度基准","X 射线等离子体约 10^7 K 量级","高电离 Fe、Si 谱线"),("周期","162.4 天进动","轨道 13.08 天"),("喷流","0.26c","双向相对论喷流"),("历史","1977–79 年发现","长期 X 射线与 VLBI 监测")]),
    ("quasar_3c273","3c273","室女座","Virgo","3C 273","3C 273","BLACK_HOLE",False,"吸积盘温度","ACCRETION_PLASMA","BLACK_HOLE","QUASAR",1.0e5,0.0,24.0,0.15,"PROBABILITY",0,"宽线区风 7000 km/s","类星体 光变","RADIATION",
     ["3C273","类星体 3C 273"],["黑洞","类星体","喷流"],"BLACK_HOLE",("#0A0E1C","#202A52","#10142A","#0A0E1C","#05060C"),
     [("温度基准","吸积盘约 10^4–10^5 K","日冕约 10^9 K"),("红移","z = 0.158","光行距离约 24 亿光年"),("喷流","视超光速","长期首个确认类星体"),("历史","长期至今","长期多波段光变监测")]),
    ("star_betelgeuse","betelgeuse","猎户座","Orion","参宿四","Betelgeuse","SUPERNOVA_PROGENITOR",False,"光球温度","PHOTOSPHERE","SUPERNOVA_PROGENITOR","STELLAR_WIND",3600.0,150.0,9600.0,0.22,"DETERMINISTIC",0,"星风 30 km/s","尘埃 透明度 0.8","DUST",
     ["参宿四","Alpha Orionis","Betelgeuse"],["超新星","红超巨星","星风","中微子"],"SUPERNOVA_PROGENITOR",("#1A0E0A","#4A1E12","#1A0C08","#120A08","#080404"),
     [("温度基准","光球 3,600±200 K","红超巨星表面"),("距离质量","约 408–548 ly","质量约 14–19 M☉"),("周期","约 400 天","次周期约 6 年；2019 大变暗为尘埃"),("历史","1837 年起变光记录","Harper 2008、Dupree 2020")]),
    ("star_eta_carinae","eta_carinae","船底座","Carina","海山二","Eta Carinae","SUPERNOVA_PROGENITOR",False,"主星表面温度","PHOTOSPHERE","SUPERNOVA_PROGENITOR","STELLAR_WIND",25000.0,3000.0,48550.0,0.75,"DETERMINISTIC",0,"星风碰撞 1000 km/s","双星 5.54 年","WIND",
     ["海山二","Eta Carinae","船底座η"],["超新星候选","亮蓝变星","双星","星风碰撞"],"SUPERNOVA_PROGENITOR",("#140A12","#4A1630","#1A0A16","#100810","#060406"),
     [("温度基准","主星 15,000–30,000 K","伴星约 37,200 K"),("轨道","5.54 年","下次近星点约 2031"),("事件","1843 大喷发","超新星相似体，不是真超新星"),("历史","1677 年哈雷记录","长期 X 射线极小监测")]),
    ("sn1987a","sn1987a","大麦哲伦云","Large Magellanic Cloud","SN 1987A","SN 1987A","SUPERNOVA_REMNANT",False,"激波等离子体温度","SHOCK_PLASMA","SUPERNOVA_REMNANT","SHOCK",3.3e7,0.0,24.0,0.10,"DETERMINISTIC",0,"激波 1500 km/s","激波 前沿","RADIATION",
     ["SN1987A","1987A","超新星1987A"],["超新星","遗迹","中微子","激波"],"SUPERNOVA_REMNANT",("#0A0A1A","#2A1A5A","#1A0A2A","#0A0818","#04040C"),
     [("温度基准","激波等离子体约 3.3×10^7 K","XRISM 2025 2.84 keV"),("中微子","24 事例","长期早于光约 3 小时"),("结构","三重环","赤道环与两个外环"),("历史","长期爆发","持续 30 余年多波段监测")]),
    ("crab_nebula","crab","金牛座","Taurus","蟹状星云","Crab Nebula","SUPERNOVA_REMNANT",False,"丝状气体温度","SURFACE","SUPERNOVA_REMNANT","PULSAR",14500.0,0.0,24.0,0.30,"DETERMINISTIC",0,"脉冲星风 1500 km/s","同步辐射 活跃","RADIATION",
     ["M1","蟹状星云 M1","Crab"],["超新星","遗迹","脉冲星","同步辐射"],"SUPERNOVA_REMNANT",("#0A0C18","#153048","#101A2A","#080C14","#04060A"),
     [("温度基准","丝状体 11,000–18,000 K","X 射线为同步辐射，无统一热温度"),("脉冲星","33.1 ms","长期发现，长期最大 glitch"),("历史","1054 年记录","天关客星，970 年观测史"),("距离","约 6,500 ly","直径约 11 ly，膨胀约 1500 km/s")]),
    ("cas_a","cas_a","仙后座","Cassiopeia","A","Cassiopeia A","SUPERNOVA_REMNANT",False,"激波等离子体温度","SHOCK_PLASMA","SUPERNOVA_REMNANT","SHOCK",5.0e7,0.0,24.0,0.48,"DETERMINISTIC",0,"激波 7500 km/s","激波 前沿","RADIATION",
     ["仙后座A","Cas A","仙后座 A"],["超新星","遗迹","X射线","JWST"],"SUPERNOVA_REMNANT",("#0A0C18","#1E3C56","#121C2C","#0A0C14","#04060A"),
     [("温度基准","X 射线气体约 5×10^7 K","激波速度约 7500 km/s"),("历史","约 1680 年爆发","长期射电发现"),("观测","Chandra 1999","JWST 2023；44Ti 分布"),("距离","约 11,000 ly","银河系最年轻核心坍缩遗迹之一")]),
    ("tycho_snr","tycho","仙后座","Cassiopeia","第谷超新星遗迹","Tycho's Supernova Remnant","SUPERNOVA_REMNANT",False,"激波气体温度","SHOCK_PLASMA","SUPERNOVA_REMNANT","SHOCK",5.0e7,0.0,24.0,0.62,"DETERMINISTIC",0,"激波 1800 km/s","激波 壳层","RADIATION",
     ["第谷遗迹","SN 1572","Tycho SNR"],["超新星","遗迹","Ia型","第谷"],"SUPERNOVA_REMNANT",("#0A0E18","#263A52","#141E30","#0A0E16","#04060A"),
     [("温度基准","激波气体约 10^7–10^8 K（约）","暖尘埃约 90 K"),("历史","1572 年爆发","第谷记录，3C 10"),("运动","Hα 约 1800 km/s","X 射线壳层"),("类型","Ia 型超新星","Gomez 2011、Kirshner 1987")]),
    ("sgr_1806_20","sgr_1806","银河系","Milky Way","SGR 1806-20","SGR 1806-20","MAGNETAR",False,"磁星表面温度","MAGNETAR_SURFACE","MAGNETAR","MAGNETAR",7.2e6,0.0,24.0,0.18,"PROBABILITY",0,"磁层粒子流","磁场 10^15 G","RADIATION",
     ["SGR1806-20","SGR 1806-20","磁星"],["磁星","中子星","巨耀发","星震"],"MAGNETAR",("#100A18","#3A1E5A","#1C0E2C","#100A18","#06040A"),
     [("温度基准","磁星表面 kT 0.62 keV","约 7.2×10^6 K"),("磁场","约 10^15 G","软伽马射线重复源"),("巨耀发","2004-12-27","主尖峰约 0.5 秒，尾随约 50 个 7.56 秒脉冲"),("历史","长期 SGR 类发现","Hurley 2005、Younes 2017")]),
    ("sgr_j1935_2154","sgr_1935","银河系","Milky Way","SGR J1935+2154","SGR J1935+2154","MAGNETAR",False,"磁星表面温度","MAGNETAR_SURFACE","MAGNETAR","MAGNETAR",6.0e6,0.0,24.0,0.56,"PROBABILITY",0,"射电暴 候选","FRB 200428","RADIATION",
     ["SGR1935+2154","SGR J1935+2154","FRB 200428"],["磁星","FRB","快速射电暴","中子星"],"MAGNETAR",("#0C0A1C","#2C245C","#16122E","#0C0A18","#05040C"),
     [("温度基准","宁静态 kT≈0.5 keV","约 6×10^6 K；暴发时 1.63 keV"),("事件","FRB 200428","2020-04-28，与 X 射线暴双峰同步"),("自转","3.24 s","长期 spin-down glitch"),("历史","长期发现","Bochenek 2020、Israel 2016、Ge 2024")]),
    ("titan","titan","土星","Saturn","土卫六","Titan","MOON",True,"地表温度","SURFACE","MOON","TITAN",93.7,3.0,382.69,0.35,"DETERMINISTIC",0,"甲烷风 5 m/s","甲烷 循环","WIND",
     ["Titan","泰坦","土卫6"],["卫星","甲烷","甲烷雨","甲烷湖","着陆"],"TITAN",("#1A140C","#5A4220","#241A0C","#120E08","#080604"),
     [("温度基准","地表 94 K","94 K，气压 1.5 bar"),("天气循环","甲烷云雨湖海","土星年 29.5 年季节"),("发现","1655 年","Huygens 2005 着陆，Cassini 2004–2017"),("地貌","湖泊与河道","Nature Geoscience 2018")]),
    ("io","io","木星","Jupiter","木卫一","Io","MOON",True,"地表温度","SURFACE","MOON","VOLCANO",110.0,20.0,42.46,0.12,"DETERMINISTIC",0,"火山羽流 1 km/s","SO₂ 活跃","DUST",
     ["Io","木卫1","艾奥"],["卫星","火山","SO2","着陆"],"IO",("#18120A","#6A5418","#2A1E0A","#140E06","#080604"),
     [("温度基准","平均约 110 K","火山热点 1,300–1,600 K"),("天气","SO₂ 大气食相塌缩","每约 1.7 天一次；羽流 300–400 km"),("轨道","1.769 天","与木星潮汐锁定"),("历史","1610 年发现","Voyager 1979、Galileo、Juno")]),
    ("enceladus","enceladus","土星","Saturn","土卫二","Enceladus","MOON",True,"地表温度","SURFACE","MOON","GEYSER",75.0,12.0,32.89,0.40,"DETERMINISTIC",0,"喷泉 400 m/s","虎纹 喷泉","WIND",
     ["Enceladus","恩克拉多斯","土卫2"],["卫星","冰喷泉","冰下海洋","着陆"],"ENCELADUS",("#0A141C","#205A78","#0E2230","#081018","#04080C"),
     [("温度基准","表面平均 75 K","虎纹热点最高约 145 K"),("喷泉","101 个喷口","约 400 m/s；JWST 羽流约 10,000 km"),("周期","1.370 天","潮汐周期"),("历史","1789 年发现","Cassini 2005 起、JWST 2023")]),
    ("wasp_76b","wasp_76b","飞马座","Pegasus","WASP-76b","WASP-76b","PLANET",False,"云顶温度","SURFACE","EXOPLANET","IRON_RAIN",1950.0,550.0,43.44,0.55,"DETERMINISTIC",0,"铁风 5 km/s","铁雨 傍晚","DUST",
     ["WASP 76b","WASP-76b","铁雨行星"],["系外行星","超热木星","铁雨","铁风"],"HOT_JUPITER",("#1A0E0E","#7A2A22","#2A1212","#140A0C","#080404"),
     [("温度基准","昼面约 2,500 K","夜面约 1,300–1,500 K；铁凝结"),("周期","1.8 天","潮汐锁定"),("事件","傍晚铁雨","Fe I 蓝移约 −4.7 km/s"),("历史","2016 公布","ESO 2020、ESPRESSO 2024")]),
    ("cancri_55_e","cancri_55_e","巨蟹座","Cancer","55 Cancri e","55 Cancri e","PLANET",False,"熔岩海表面温度","SURFACE","EXOPLANET","LAVA",1800.0,450.0,17.68,0.25,"DETERMINISTIC",0,"岩浆海热对流","岩浆海","TEMPERATURE",
     ["55 Cnc e","巨蟹座55e","Janssen"],["系外行星","熔岩行星","岩浆洋","潮汐锁定"],"LAVA_PLANET",("#1A0C06","#8A3410","#2A1206","#140A04","#080402"),
     [("温度基准","昼面约 1,800 K","JWST MIRI 2024；大气再分配降温"),("周期","0.737 天","潮汐锁定"),("大气","CO₂/CO 或 N₂ 争议","火山云可能短暂出现"),("历史","长期发现","2024 JWST、Zilinskas 2025")]),
    ("bh_grs1915","grs1915","天鹰座","Aquila","GRS 1915+105","GRS 1915+105","BLACK_HOLE",False,"吸积盘内缘温度","ACCRETION_PLASMA","BLACK_HOLE","XRAY_BINARY",1.2e7,3.0e6,812.4,0.28,"DETERMINISTIC",0,"伴星风 1200 km/s","X射线 微类星体","RADIATION",
     ["GRS 1915+105","1915+105"],["黑洞","微类星体","X射线双星"],"BLACK_HOLE",("#090C18","#1D2440","#0C0E18","#080A12","#04050A"),
     [("温度基准","吸积盘内缘约 10^7 K","间接测定"),("轨道","33.85 天","微类星体双星轨道"),("喷流","相对论喷流","陈旧态与硬态切换"),("历史","1992 年发现","微类星体长期监测")]),
    ("bh_v404_cyg","v404_cyg","天鹅座","Cygnus","V404 Cygni","V404 Cygni","BLACK_HOLE",False,"吸积盘内缘温度","ACCRETION_PLASMA","BLACK_HOLE","XRAY_BINARY",1.1e7,3.0e6,155.35,0.44,"DETERMINISTIC",0,"伴星风 1400 km/s","X射线 暴发","RADIATION",
     ["V404 Cyg","V404 Cygni"],["黑洞","X射线新星","吸积盘"],"BLACK_HOLE",("#090C18","#202540","#0C0E18","#080A12","#04050A"),
     [("温度基准","吸积盘内缘约 10^7 K","间接测定"),("轨道","6.473 天","暴发不周期"),("暴发","2015 强暴发","射电与硬 X 射线喷流"),("历史","1979 年发现","长期低态监测")]),
    ("nova_rs_ophiuchi","rs_ophiuchi","蛇夫座","Ophiuchus","RS Ophiuchi","RS Ophiuchi","NOVA",False,"再发新星包层温度","NOVA_SURFACE","NOVA","NOVA",8.0e6,0.0,24.0,0.33,"EVENT",0,"新星包层风 4000 km/s","再发新星 再发间隔约 15 年","RADIATION",
     ["RS Oph","RS Ophiuchi"],["新星","再发新星","白矮星","红巨星"],"SUPERNOVA_PROGENITOR",("#1A0A12","#56301C","#24120C","#10070A","#060304"),
     [("温度基准","爆发包层约 10^6–10^7 K","间接测定"),("再发间隔","约 15 年（9–27 年）","1898 至今多次爆发"),("风场","4000 km/s","激波与尘/电离线"),("历史","长期记录","2021 爆发多波段观测")]),
    ("nova_t_coronae_borealis","t_coronae_borealis","北冕座","Corona Borealis","T Coronae Borealis","T Coronae Borealis","NOVA",False,"再发新星包层温度","NOVA_SURFACE","NOVA","NOVA",7.5e6,0.0,24.0,0.67,"EVENT",0,"新星包层风 3000 km/s","再发新星 再发间隔约 80 年","RADIATION",
     ["T CrB","Corona Borealis nova"],["新星","再发新星","白矮星","红巨星"],"SUPERNOVA_PROGENITOR",("#1A0A12","#4A301C","#20120C","#10070A","#060304"),
     [("温度基准","爆发包层约 10^6–10^7 K","间接测定"),("再发间隔","平均约 79.9 年（78.4–81.4 年）","上次爆发 1946 年"),("状态","低态观测中","截至 2026-07 未爆发"),("历史","1866 年发现","再发新星候选")]),
    ("sn1006","sn1006","豺狼座","Lupus","SN 1006","SN 1006","SUPERNOVA_REMNANT",False,"激波等离子体温度","SHOCK_PLASMA","SUPERNOVA_REMNANT","SHOCK",5.5e7,0.0,24.0,0.52,"DETERMINISTIC",0,"激波 2900 km/s","Ia型遗迹 壳层","RADIATION",
     ["SN 1006","超新星1006"],["超新星","遗迹","Ia型","激波"],"SUPERNOVA_REMNANT",("#080B18","#243755","#10192C","#080B14","#04050A"),
     [("温度基准","激波气体约 10^7–10^8 K","间接测定"),("历史","1006 年爆发","中外史籍记录"),("壳层","约 19 pc","非热射电与 X 射线壳"),("类型","Ia 型候选","白矮星热核爆炸")]),
    ("kepler_snr","kepler_snr","蛇夫座","Ophiuchus","开普勒超新星遗迹","Kepler Supernova Remnant","SUPERNOVA_REMNANT",False,"激波等离子体温度","SHOCK_PLASMA","SUPERNOVA_REMNANT","SHOCK",5.2e7,0.0,24.0,0.58,"DETERMINISTIC",0,"激波 4200 km/s","Ia型遗迹 壳层","RADIATION",
     ["Kepler SNR","SN 1604","开普勒遗迹"],["超新星","遗迹","Ia型","激波"],"SUPERNOVA_REMNANT",("#080B18","#263950","#111A2C","#080B14","#04050A"),
     [("温度基准","激波气体约 10^7–10^8 K","间接测定"),("历史","1604 年爆发","开普勒记录"),("壳层","约 4 pc","致密星际介质相互作用"),("类型","Ia 型候选","多波段光谱与元素丰度")]),
    ("crab_pulsar","crab_pulsar","金牛座","Taurus","蟹状星云脉冲星","Crab Pulsar","SUPERNOVA_REMNANT",False,"脉冲星风粒子温度","SHOCK_PLASMA","SUPERNOVA_REMNANT","PULSAR",1.0e6,0.0,24.0,0.20,"DETERMINISTIC",0,"脉冲星风 1500 km/s","脉冲周期 33 ms","RADIATION",
     ["Crab Pulsar","PSR B0531+21"],["脉冲星","超新星遗迹","同步辐射"],"MAGNETAR",("#080C18","#18304A","#0E1828","#080C14","#04060A"),
     [("温度基准","星风粒子温度约 10^6 K","间接测定"),("周期","33.1 ms","射电脉冲与 X 射线脉冲"),("星云","蟹状星云","1054 年超新星遗迹"),("历史","1968 年发现脉冲星","长期定时与爆发监测")]),
    ("triton","triton","海王星","Neptune","海卫一","Triton","MOON",True,"地表温度","SURFACE","MOON","GEYSER",38.0,8.0,141.04,0.36,"DETERMINISTIC",0,"氮风 10 m/s","氮冰 冻融","WIND",
     ["Triton","海卫1"],["卫星","氮冰","间歇喷发","逆行轨道"],"PLUTO_ICE",("#08131A","#1E4A5C","#0C1D28","#081018","#04080A"),
     [("温度基准","地表约 38 K","氮与甲烷冰表面"),("轨道","5.877 天","潮汐锁定且逆行"),("喷发","氮冰下活动","Voyager 1989 与地基观测"),("历史","1846 年发现","海王星捕获卫星")]),
    ("europa","europa","木星","Jupiter","木卫二","Europa","MOON",True,"地表温度","SURFACE","MOON","GEYSER",110.0,18.0,85.23,0.48,"DETERMINISTIC",0,"水汽羽流 300 m/s","冰壳喷泉","WIND",
     ["Europa","木卫2","欧罗巴"],["卫星","冰壳","地下海洋","喷泉"],"ENCELADUS",("#0A1218","#31566A","#101F28","#081018","#04080A"),
     [("温度基准","表面约 86–150 K","赤道与极区差异"),("周期","3.551 天","潮汐锁定"),("羽流","水汽候选","HST 与木卫二相关观测"),("历史","1610 年发现","Galileo 与 Juno 观测")]),
    ("ceres","ceres","小行星带","Asteroid Belt","谷神星","Ceres","DWARF_PLANET",True,"地表温度","SURFACE","DWARF_PLANET","ICE",168.0,25.0,9.07,0.31,"DETERMINISTIC",0,"低密度尘气流","冰幔 蒸发","DUST",
     ["Ceres","矮行星谷神星"],["矮行星","冰幔","盐沉积","着陆"],"MOON_NIGHT",("#101118","#3C4048","#181A20","#0C0E12","#060708"),
     [("温度基准","表面约 168 K","白昼可接近 235 K"),("自转","9.074 h","昼夜温差明显"),("地貌","Occator/Cerealia","盐类与卤水相关"),("历史","1801 年发现","Dawn 2015–2018")]),
    ("kelt_9b","kelt_9b","天鹅座","Cygnus","KELT-9b","KELT-9b","PLANET",False,"昼侧云顶温度","SURFACE","EXOPLANET","IRON_RAIN",3820.0,780.0,35.547,0.62,"DETERMINISTIC",0,"超热大气风 11.7 km/s","原子铁 大气逃逸","DUST",
     ["KELT-9 b","KELT 9b","超热木星"],["系外行星","超热木星","铁蒸气","大气逃逸"],"HOT_JUPITER",("#1A0A08","#803022","#2A100C","#140806","#080402"),
     [("温度基准","昼侧约 4,600 K","夜侧约 3,040 K（TESS 相位曲线）"),("周期","1.481 天","近潮汐锁定"),("大气","原子铁与钛逃逸","宿主星 UV 强"),("历史","2017 公布","TESS 与地基光谱")]),
    ("milky_way","milky_way","银河系","Milky Way","银河系银核观测面","Milky Way","GALAXY",False,"银道面粒子温度","SURFACE","GALAXY","GALAXY",1.0e6,0.0,24.0,0.40,"DETERMINISTIC",0,"银道面粒子流","银河系 冬夏季观测","RADIATION",
     ["Milky Way","银河系","银道面","银心"],["银河系","星表","银道面","观测"],"GALAXY",("#080A18","#1E2A50","#0C1024","#080A12","#04050A"),
     [("温度基准","银道面粒子温度","非热粒子，非固体表面"),("观测面","银核与银道面","地面与太空望远镜"),("季节","冬夏季可视差异","由地球公转与夜晚方向决定"),("历史","长期观测","星表与星图综合")]),
    ("k2_141b","k2_141","K2-141","K2-141","K2-141b","K2-141 b","PLANET",False,"昼侧表面温度","SURFACE","EXOPLANET","ROCK_RAIN",2049.0,300.0,6.728,0.30,"DETERMINISTIC",0,"超音速风 1.75 km/s","岩雨 循环","TEMPERATURE",
     ["K2-141b","K2-141 b","岩石雨行星"],["系外行星","超短周期","岩雨","岩浆洋","潮汐锁定"],"LAVA_PLANET",("#1A0C06","#8A3410","#2A1206","#140A04","#080402"),
     [("温度基准","昼侧约 2,049 K","A&A 2022 相位曲线；昼夜温差显著"),("轨道","0.28 天（约 6.7 小时）","超短周期，潮汐锁定"),("天气","岩雨与岩浆洋","超音速风约 1.75 km/s（MNRAS 2020 模型）"),("历史","2018 公布","K2 发现，Spitzer 相位曲线后续观测")]),
    ("bennu","bennu","小行星带","Asteroid Belt","贝努","Bennu","ASTEROID",True,"地表温度","SURFACE","ASTEROID","ASTEROID",300.0,100.0,4.296,0.30,"DETERMINISTIC",0,"微重力 扬尘","颗粒弹射 300+","DUST",
     ["Bennu","101955 贝努"],["小行星","近地天体","颗粒弹射","热疲劳"],"MOON_NIGHT",("#14100C","#4A3A28","#1C140C","#0E0A08","#060404"),
     [("温度基准","赤道昼约 400 K","夜约 200 K；昼夜变幅约 200 K"),("自转","4.296 小时","太阳系最快自转之一，冰石堆积"),("活动","300+ 次颗粒弹射","午后至傍晚集中；热疲劳万年裂解巨石"),("历史","1999 年发现","OSIRIS-REx 2020 采样，2023 送回 121.6 g")]),
    ("comet_67p","comet_67p","彗星","Comet","丘泽彗星 67P","67P/Churyumov-Gerasimenko","COMET",True,"核面温度","SURFACE","COMET","GEYSER",205.0,25.0,12.4,0.35,"DETERMINISTIC",0,"昼侧升华喷流","水冰 日循环","WIND",
     ["67P","Churyumov-Gerasimenko","楚留莫夫彗星"],["彗星","木星族","水冰升华","着陆"],"PLUTO_ICE",("#0C1014","#2E4456","#121C26","#0A1016","#05080C"),
     [("温度基准","全盘平均约 205 K","昼侧 180–230 K，热惯量极低"),("自转","12.4 小时","水冰昼升华、夜再凝结"),("季节","6.45 年轨道","北半球长夏、南半球短夏剥蚀"),("历史","1969 年发现","Rosetta 2014–2016 首次环绕彗核")]),
    ("charon","charon","冥王星","Pluto","冥卫一","Charon","MOON",True,"表面温度","SURFACE","ICE_WORLD","ICE",44.0,4.0,153.29,0.50,"DETERMINISTIC",0,"无大气 静风","托林 极冠","TEMPERATURE",
     ["Charon","卡戎","冥卫1"],["卫星","潮汐锁定","托林","冰面"],"PLUTO_ICE",("#120E10","#3C3238","#181216","#0C0A0C","#060506"),
     [("温度基准","REX 昼 47.2 K / 夜 40.9 K","无大气，表面温度极稳"),("潮汐","6.387 天","与冥王星互锁，一面永远相望"),("极冠","Mordor Macula","冥王星逃逸甲烷被紫外加工染红"),("历史","1978 年发现","2015 New Horizons 掠过")]),
    ("mimas","mimas","土星","Saturn","土卫一","Mimas","MOON",True,"表面温度","SURFACE","ICE_WORLD","ICE",64.0,8.0,22.62,0.20,"DETERMINISTIC",0,"无大气 静风","年轻 地下海洋","TEMPERATURE",
     ["Mimas","米玛斯","土卫1"],["卫星","冰面","地下海洋","撞击坑"],"PLUTO_ICE",("#0E1218","#2E4252","#141E28","#0A1014","#05080A"),
     [("温度基准","约 64 K","CIRS 昼热异常 74–88 K 低于预期"),("自转","22.62 小时","潮汐锁定；昼夜各约 11.3 小时"),("地下海洋","推断存在","冰壳下 20–30 km，年轻于 2500 万年"),("撞击坑","赫歇尔坑 130 km","约 1/3 直径，几乎解体"),("历史","1780 年发现","2024 Nature 地下海洋推断")]),
    ("miranda","miranda","天王星","Uranus","天卫五","Miranda","MOON",True,"表面温度","SURFACE","ICE_WORLD","ICE",60.0,12.0,33.91,0.40,"DETERMINISTIC",0,"无大气 静风","Verona Rupes","TEMPERATURE",
     ["Miranda","天卫5"],["卫星","冰面","悬崖","极昼极夜"],"PLUTO_ICE",("#0E1418","#324450","#161E26","#0A1014","#05080A"),
     [("温度基准","平均约 60 K","日下点 84–86 K（Voyager 2 IRIS）"),("地貌","Verona Rupes","悬崖约 5–15 km，太阳系最高"),("昼夜","42 年极昼极夜","天王星 98° 倾角，轨道 1.413 天"),("历史","1948 年发现","唯一近掠影像来自 1986 Voyager 2")]),
    ("star_sirius_b","sirius_b","大犬座","Canis Major","天狼星 B","Sirius B","STAR",False,"光球温度","PHOTOSPHERE","WHITE_DWARF","WHITE_DWARF",25200.0,0.0,24.0,0.50,"DETERMINISTIC",0,"氢层 静默","高温 稳态","TEMPERATURE",
     ["Sirius B","天狼伴星","白矮星"],["恒星","白矮星","致密星","双星"],"SUN_PHOTOSPHERE",("#0E1420","#3C5580","#16203A","#0A0F1A","#06080F"),
     [("温度基准","有效温度 25,200 K","光度仅 0.02 L☉"),("尺寸","半径约 5,634 km","比地球略小；log g≈8.59"),("大气","氢层极薄","约十米厚；尚未碳结晶"),("历史","1862 年发现","首颗确认白矮星"),("节律","无周期 稳态","白矮星演化以十亿年计")]),
    ("star_luhman_16b","luhman_16b","船帆座","Vela","鲁赫曼 16B","Luhman 16B","STAR",False,"光球温度","PHOTOSPHERE","BROWN_DWARF","BROWN_DWARF",1250.0,60.0,5.28,0.30,"DETERMINISTIC",0,"云带环流","变云 光变","TEMPERATURE",
     ["Luhman 16B","WISE 1049B","褐矮星"],["恒星","褐矮星","变云","近邻"],"HOT_JUPITER",("#140C0A","#5A3020","#1C120C","#0E0A08","#060404"),
     [("温度基准","有效温度约 1,250 K","HST 光变 7–11%"),("自转","5.28 小时","一个自转周内云形即变"),("云系","硅酸盐云+甲烷吸收","双成分云模型（理论预期）"),("历史","2013 年发现","6.5 光年，最近的褐矮星")]),
    ("vela_pulsar","vela_pulsar","船帆座","Vela","船帆座脉冲星","Vela Pulsar","STAR",False,"表面温度","MAGNETAR_SURFACE","NEUTRON_STAR","PULSAR",680000.0,0.0,24.0,0.45,"DETERMINISTIC",0,"脉冲星风 0.7c","自转突增 约每 3 年","RADIATION",
     ["Vela","PSR B0833-45","船帆座脉冲星"],["脉冲星","中子星","glitch","超新星遗迹"],"SUPERNOVA_REMNANT",("#0C0E1A","#24345C","#121830","#0A0E18","#05060C"),
     [("温度基准","表面约 0.68 MK","磁场氢大气模型（Chandra）"),("脉冲","89.3 ms","每秒 11.2 转的灯塔"),("风云","喷流 0.7c","脉冲星风星云与赤道环"),("事件","glitch 约每 3 年","自转突然加速，独有天气事件"),("历史","1967 年发现","首个射电脉冲星；距离约 1,000 光年")]),
    ("jwst_l2","jwst_l2","日地 L2","Sun-Earth L2","韦布望远镜","JWST","PROBE",False,"平台温度","PROBE_PLATFORM","OBSERVATORY","PROBE",170.0,130.0,24.0,0.50,"DETERMINISTIC",0,"无风 深空","遮阳板 能量漏斗","TEMPERATURE",
     ["JWST","韦布","James Webb"],["深空","观测平台","遮阳板","L2"],"GALAXY",("#0A0A12","#1A1E3A","#0E1020","#08080F","#040408"),
     [("温度基准","热侧 300 K / 冷侧 40 K","五层遮阳板 200 kW→约 1 W"),("轨道","日地 L2 晕轨道","距地 150 万 km，约 6 个月周期"),("环境","被动制冷","无需制冷剂的永冬观测位"),("历史","2021 年发射","2022 首批科学图像")]),
    ("trappist_1b","trappist_1b","宝瓶座","Aquarius","TRAPPIST-1b","TRAPPIST-1b","PLANET",True,"昼侧表面温度","SURFACE","EXOPLANET","BARE_ROCK",490.0,30.0,36.26,0.35,"DETERMINISTIC",0,"无大气 静风","裸岩 无大气","TEMPERATURE",
     ["TRAPPIST 1b","TRAPPIST-1 b"],["系外行星","裸岩","潮汐锁定","宜居带"],"EXO_ROCKY",("#160E0C","#5A2E1C","#1C100A","#0E0A08","#060404"),
     [("温度基准","昼侧约 490 K","JWST 相位曲线 490±17 K，裸岩无热点偏移"),("轨道","1.51 天","超短周期，潮汐锁定"),("环境","无大气","昼夜温差由辐射冷却主导"),("历史","2016 公布","TRAPPIST-1 七行星系统首颗")]),
    ("trappist_1c","trappist_1c","宝瓶座","Aquarius","TRAPPIST-1c","TRAPPIST-1c","PLANET",True,"昼侧表面温度","SURFACE","EXOPLANET","BARE_ROCK",380.0,30.0,58.12,0.20,"DETERMINISTIC",0,"无大气 静风","薄大气 争议","TEMPERATURE",
     ["TRAPPIST 1c","TRAPPIST-1 c"],["系外行星","岩质","潮汐锁定","宜居带"],"EXO_ROCKY",("#141010","#4E3428","#1A120E","#0C0A08","#060404"),
     [("温度基准","昼侧约 380 K","JWST 相位曲线 380±31 K；薄大气存争议"),("轨道","2.42 天","潮汐锁定"),("环境","大气再分配候补","昼侧低于裸岩上限"),("历史","2016 公布","TRAPPIST-1 七行星系统第二颗")]),
    ("trappist_1d","trappist_1d","宝瓶座","Aquarius","TRAPPIST-1d","TRAPPIST-1d","PLANET",True,"地表温度","SURFACE","EXOPLANET","HABITABLE",265.0,20.0,97.19,0.30,"DETERMINISTIC",0,"环星气流","宜居带 候选","TEMPERATURE",
     ["TRAPPIST 1d","TRAPPIST-1 d"],["系外行星","岩质","宜居带","潮汐锁定"],"EXO_ROCKY",("#0E1216","#2E4456","#141C26","#0A1014","#05080C"),
     [("温度基准","Teq 约 265 K","宜居带内缘；质量与半径最小"),("轨道","4.05 天","潮汐锁定"),("大气","未测定","温室再分配待 JWST 后续"),("历史","2016 公布","TRAPPIST-1 七行星系统第三颗")]),
    ("trappist_1f","trappist_1f","宝瓶座","Aquarius","TRAPPIST-1f","TRAPPIST-1f","PLANET",True,"地表温度","SURFACE","EXOPLANET","HABITABLE",202.0,15.0,220.96,0.45,"DETERMINISTIC",0,"环星气流","宜居带 候选","TEMPERATURE",
     ["TRAPPIST 1f","TRAPPIST-1 f"],["系外行星","岩质","宜居带","潮汐锁定"],"EXO_ROCKY",("#0D1216","#2A4050","#131B24","#090F14","#04080A"),
     [("温度基准","Teq 约 202 K","宜居带中部；冰线附近"),("轨道","9.21 天","潮汐锁定"),("大气","未测定","夜面冷阱显著"),("历史","2017 公布","TRAPPIST-1 七行星系统第六颗")]),
    ("trappist_1g","trappist_1g","宝瓶座","Aquarius","TRAPPIST-1g","TRAPPIST-1g","PLANET",True,"地表温度","SURFACE","EXOPLANET","HABITABLE",181.0,12.0,296.45,0.60,"DETERMINISTIC",0,"环星气流","宜居带 候选","TEMPERATURE",
     ["TRAPPIST 1g","TRAPPIST-1 g"],["系外行星","岩质","宜居带","潮汐锁定"],"EXO_ROCKY",("#0C1014","#283C4C","#121A22","#080E12","#04070A"),
     [("温度基准","Teq 约 181 K","宜居带外缘附近"),("轨道","12.35 天","潮汐锁定"),("大气","未测定","体积介于地球与海王星之间"),("历史","2017 公布","TRAPPIST-1 七行星系统第七颗")]),
    ("trappist_1h","trappist_1h","宝瓶座","Aquarius","TRAPPIST-1h","TRAPPIST-1h","PLANET",True,"地表温度","SURFACE","EXOPLANET","ICE",148.0,10.0,450.55,0.25,"DETERMINISTIC",0,"无大气 静风","寒冷 候选","TEMPERATURE",
     ["TRAPPIST 1h","TRAPPIST-1 h"],["系外行星","冰面","潮汐锁定"],"PLUTO_ICE",("#0C1014","#26323E","#121820","#080D11","#04060A"),
     [("温度基准","Teq 约 148 K","宜居带外缘之外，冰封世界"),("轨道","18.77 天","潮汐锁定"),("大气","未测定","最外侧最冷"),("历史","2017 公布","TRAPPIST-1 七行星系统最外一颗")]),
    ("lhs_3844b","lhs_3844b","豺狼座","Lupus","LHS 3844b","LHS 3844b","PLANET",True,"昼侧表面温度","SURFACE","EXOPLANET","BARE_ROCK",535.0,235.0,10.72,0.30,"DETERMINISTIC",0,"无大气 静风","裸岩 无热点偏移","TEMPERATURE",
     ["LHS 3844 b","GJ 105-42"],["系外行星","裸岩","潮汐锁定","超短周期"],"EXO_ROCKY",("#140C0A","#4A2E20","#180F0A","#0C0806","#050303"),
     [("温度基准","昼侧约 770 K","Spitzer 实测；夜侧坍缩至近室温（约 300 K）"),("轨道","0.446 天","超短周期，潮汐锁定"),("大气","无大气","相位曲线无热点偏移"),("历史","2019 相位曲线","M 矮星裸岩世界代表")]),
    ("kepler_10b","kepler_10b","天龙座","Draco","开普勒-10b","Kepler-10b","PLANET",True,"昼侧表面温度","SURFACE","EXOPLANET","LAVA",1700.0,250.0,20.10,0.40,"DETERMINISTIC",0,"岩浆蒸汽 外流","岩浆海 彗尾","TEMPERATURE",
     ["Kepler 10b","开普勒10b"],["系外行星","熔岩","岩浆洋","潮汐锁定"],"LAVA_PLANET",("#160A06","#7A3A14","#1C0E08","#0E0A06","#060302"),
     [("温度基准","昼侧超过 1,643 K","岩浆海并拖出岩石蒸气彗尾"),("轨道","0.837 天","首颗确认的岩质系外行星"),("质量","3.3 M⊕","铁核致密"),("历史","2011 公布","Kepler 首批岩质发现")]),
    ("wasp_121b","wasp_121b","船尾座","Puppis","WASP-121b","WASP-121b","PLANET",False,"云顶温度","SURFACE","EXOPLANET","HOT_EXO",2250.0,450.0,30.59,0.55,"DETERMINISTIC",0,"超速环流","金属云 宝石雨","DUST",
     ["WASP 121b","WASP-121 b"],["系外行星","超热木星","金属云","宝石雨"],"EXO_HOT_JUPITER",("#160E12","#6E2830","#1C1016","#0E0A0C","#060405"),
     [("温度基准","昼侧约 2,700 K","夜侧约 1,800 K；水循环与金属云"),("轨道","1.275 天","潮汐锁定，近洛希极限"),("大气","刚玉凝结核","铁/镁/刚玉云候选（宝石雨）"),("历史","2016 公布","平流层反转首个确证行星")]),
    ("kepler_16b","kepler_16b","天鹅座","Cygnus","开普勒-16b","Kepler-16b","PLANET",False,"平衡温度","EQUILIBRIUM","EXOPLANET","HABITABLE",188.0,15.0,5490.6,0.50,"DETERMINISTIC",0,"环星气流","双日落","TEMPERATURE",
     ["Kepler 16b","开普勒16b"],["系外行星","环双星","气态巨行星","双日落"],"EXO_SUB_NEPTUNE",("#0E1018","#2C3050","#141626","#080A12","#04050A"),
     [("温度基准","Teq 约 188 K","双日落气态巨行星"),("轨道","228.8 天","环绕双星系统"),("大小","约 0.75 R_Jup","土星量级"),("历史","2011 公布","首颗确认环双星行星")]),
    ("toi_700_d","toi_700_d","剑鱼座","Dorado","TOI-700 d","TOI-700 d","PLANET",True,"地表温度","SURFACE","EXOPLANET","HABITABLE",269.0,15.0,898.1,0.40,"DETERMINISTIC",0,"环星气流","宜居带 候选","TEMPERATURE",
     ["TOI 700 d","TOI-700 d"],["系外行星","岩质","宜居带","M 矮星"],"EXO_ROCKY",("#0D1214","#2C4038","#131C1A","#080F0D","#040706"),
     [("温度基准","Teq 约 269 K","TESS 首个宜居带候选岩质行星"),("轨道","37.4 天","近潮汐锁定"),("大气","未测定","温和气候候选"),("历史","2020 公布","TESS 宜居带发现")]),
    ("ross_128b","ross_128b","室女座","Virgo","Ross 128b","Ross 128b","PLANET",True,"地表温度","SURFACE","EXOPLANET","HABITABLE",260.0,45.0,236.6,0.20,"DETERMINISTIC",0,"环星气流","M 矮星 耀发","RADIATION",
     ["Ross 128 b","ROSS 128b","罗斯128b"],["系外行星","岩质","宜居带","耀发"],"EXO_ROCKY",("#0D1114","#2E3C46","#141C22","#080D10","#040608"),
     [("温度基准","Teq 约 213–301 K","第二近的温带系外行星候选"),("轨道","9.86 天","近潮汐锁定"),("恒星","红矮星耀发","相对安静但仍有耀发风险"),("历史","2017 公布","CARMENES 视向速度发现")]),
    ("voyager_1","voyager_1","星际空间","Interstellar Space","旅行者 1 号","Voyager 1","PROBE",False,"星际等离子体温度","INTERSTELLAR_PLASMA","HUMAN_PROBE","DEEP_PROBE",40000.0,5000.0,24.0,0.20,"DETERMINISTIC",0,"巡航 17 km/s","距地 一光日","TEMPERATURE",
     ["旅行者1号","Voyager 1","V1"],["深空","人造天体","星际介质","探测器"],"GALAXY",("#0A0C18","#1C2448","#0E1224","#080A14","#04050A"),
     [("温度基准","星际等离子体约 4 万 K","原位实测区间 3–5 万 K（Richardson 2019）"),("位置","约 172.5 AU","2026-11 达一光日；单程光行时约 24 小时"),("状态","RTG 约 220 W","仅剩磁强计与等离子体波仪；信号预计可维持至约 2036 年"),("远方","约 4 万年后","以 1.6 光年距离掠过蛇夫座恒星 AC+79 3888"),("节律","每周采样 一次","等离子体波仪 48 秒宽带采样；约 4 个月回放")]),
    ("voyager_2","voyager_2","星际空间","Interstellar Space","旅行者 2 号","Voyager 2","PROBE",False,"星际等离子体温度","INTERSTELLAR_PLASMA","HUMAN_PROBE","DEEP_PROBE",40000.0,7000.0,24.0,0.60,"DETERMINISTIC",0,"巡航 15 km/s","穿越 日球层顶","TEMPERATURE",
     ["旅行者2号","Voyager 2","V2"],["深空","人造天体","星际介质","探测器"],"GALAXY",("#0C0E1A","#20284E","#101426","#080A14","#04050B"),
     [("温度基准","星际等离子体 3–5 万 K","穿越日球层顶时原位实测（Richardson 2019）"),("位置","约 143 AU","2018-11-05 穿越 119 AU 日球层顶"),("状态","RTG 约 215 W","磁强计、等离子体波与宇宙线仪仍在工作"),("远方","约 2035 年","抵达一光日里程碑；朝黄道以南 48° 飞行"),("节律","三仪 轮值","节电改造延长观测寿命")]),
    ("pioneer_10","pioneer_10","金牛座","Taurus","先驱者 10 号","Pioneer 10","PROBE",False,"RTG 余温","RTG_CORE","HUMAN_PROBE","SILENT_PROBE",800.0,30.0,24.0,0.40,"DETERMINISTIC",0,"漂航 12 km/s","遥指 毕宿五","TEMPERATURE",
     ["先驱者10号","Pioneer 10","P10"],["深空","人造天体","静默漂航","探测器"],"GALAXY",("#120E0A","#3A2E1E","#160F0C","#0A0806","#050403"),
     [("温度基准","RTG 核心余温约 800 K","静默后为模型推算（SNAP-19 设计值）"),("位置","约 139 AU","1997 年结束常规跟踪；2003-01-23 最后信号"),("状态","已静默","RTG 功率不足以驱动发射机"),("远方","约 200 万年后","飞掠金牛座毕宿五当前位置"),("节律","静默 漂航","2003 年后不再回传遥测")]),
    ("pioneer_11","pioneer_11","天鹰座","Aquila","先驱者 11 号","Pioneer 11","PROBE",False,"RTG 余温","RTG_CORE","HUMAN_PROBE","SILENT_PROBE",780.0,30.0,24.0,0.70,"DETERMINISTIC",0,"漂航 11 km/s","天鹰 引路","TEMPERATURE",
     ["先驱者11号","Pioneer 11","P11"],["深空","人造天体","静默漂航","探测器"],"GALAXY",("#101016","#322E42","#15121C","#0A090E","#050406"),
     [("温度基准","RTG 核心余温约 780 K","静默后为模型推算（SNAP-19 设计值）"),("位置","约 117 AU","1995-09-30 停止每日联系"),("状态","已静默","地球移出天线视场后无法回指"),("远方","约 400 万年后","掠过天鹰座 λ 星附近"),("节律","静默 漂航","1995 年后不再回传遥测")]),
]

def scene_colors(colors):
    top, mid, bot, ctop, cbot = colors
    return {
        "kind": "",  # filled per object
        "topColor": top, "midColor": mid, "bottomColor": bot,
        "contentTopColor": ctop, "contentBottomColor": cbot,
        "accentStartColor": "#9AD4F0", "accentMidColor": "#F1D77D", "accentEndColor": "#F0B16E",
    }

SHORT_LABELS = {
    "nova_t_coronae_borealis": ("北冕座T", "T Coronae Borealis"),
    "nova_rs_ophiuchi": ("RS Oph", "蛇夫座"),
    "sgr_j1935_2154": ("SGR J1935+2154", "银河系"),
    "bh_grs1915": ("GRS 1915+105", "天鹰座"),
    "cancri_55_e": ("55 Cancri e", "巨蟹座"),
    "wasp_76b": ("WASP-76b", "飞马座"),
    "k2_141b": ("K2-141b", "K2-141 恒星"),
    "sgr_1806_20": ("SGR 1806-20", "银河系"),
    "quasar_3c273": ("3C 273", "室女座"),
    "bh_ss433": ("SS 433", "天鹰座"),
    "sn1987a": ("SN 1987A", "大麦哲伦云"),
    "bh_m87": ("M87*", "室女座"),
    "bh_cyg_x1": ("天鹅座 X-1", "天鹅座"),
    "comet_67p": ("67P 彗星", "木星族彗星"),
    "star_sirius_b": ("天狼星B", "大犬座"),
    "star_luhman_16b": ("鲁赫曼16B", "船帆座"),
    "voyager_1": ("旅行者 1 号", "星际空间"),
    "voyager_2": ("旅行者 2 号", "星际空间"),
    "pioneer_10": ("先驱者 10 号", "金牛座"),
    "pioneer_11": ("先驱者 11 号", "天鹰座"),
    "vela_pulsar": ("船帆座脉冲星", "船帆座"),
    "jwst_l2": ("韦布望远镜", "日地 L2"),
    "trappist_1b": ("TRAPPIST-1b", "宝瓶座"),
    "trappist_1c": ("TRAPPIST-1c", "宝瓶座"),
    "trappist_1d": ("TRAPPIST-1d", "宝瓶座"),
    "trappist_1f": ("TRAPPIST-1f", "宝瓶座"),
    "trappist_1g": ("TRAPPIST-1g", "宝瓶座"),
    "trappist_1h": ("TRAPPIST-1h", "宝瓶座"),
    "lhs_3844b": ("LHS 3844b", "豺狼座"),
    "kepler_10b": ("开普勒-10b", "天龙座"),
    "wasp_121b": ("WASP-121b", "船尾座"),
    "kepler_16b": ("开普勒-16b", "天鹅座"),
    "toi_700_d": ("TOI-700 d", "剑鱼座"),
    "ross_128b": ("Ross 128b", "室女座"),
}

PERIOD_KINDS = {
    "bh_sgr_a": "NONE", "bh_m87": "NONE", "bh_cyg_x1": "ORBIT", "bh_ss433": "PRECESSION",
    "quasar_3c273": "NONE", "star_betelgeuse": "NONE", "star_eta_carinae": "ORBIT",
    "sn1987a": "NONE", "crab_nebula": "NONE", "cas_a": "NONE", "tycho_snr": "NONE",
    "sgr_1806_20": "NONE", "sgr_j1935_2154": "NONE", "titan": "SOLAR_DAY", "io": "ORBIT",
    "enceladus": "ORBIT", "wasp_76b": "ORBIT", "cancri_55_e": "ORBIT", "k2_141b": "ORBIT", "bh_grs1915": "ORBIT",
    "bh_v404_cyg": "ORBIT", "nova_rs_ophiuchi": "NONE", "nova_t_coronae_borealis": "NONE",
    "sn1006": "NONE", "kepler_snr": "NONE", "crab_pulsar": "NONE", "triton": "ORBIT",
    "europa": "ORBIT", "ceres": "SOLAR_DAY", "kelt_9b": "ORBIT", "milky_way": "NONE",
    "bennu": "SOLAR_DAY", "comet_67p": "SOLAR_DAY", "charon": "ORBIT", "mimas": "SOLAR_DAY",
    "miranda": "ORBIT", "star_sirius_b": "NONE", "star_luhman_16b": "SOLAR_DAY",
    "vela_pulsar": "NONE", "jwst_l2": "NONE",
    "trappist_1b": "ORBIT", "trappist_1c": "ORBIT", "trappist_1d": "ORBIT", "trappist_1f": "ORBIT",
    "trappist_1g": "ORBIT", "trappist_1h": "ORBIT", "lhs_3844b": "ORBIT", "kepler_10b": "ORBIT",
    "wasp_121b": "ORBIT", "kepler_16b": "NONE", "toi_700_d": "NONE", "ross_128b": "ORBIT",
    "voyager_1": "NONE", "voyager_2": "NONE", "pioneer_10": "NONE", "pioneer_11": "NONE",
}
ORBIT_PERIOD_HOURS = {"bh_ss433": 313.92}
PRECESSION_PERIOD_HOURS = {"bh_ss433": 3897.6}
WATCH_URLS = {
    "bh_m87": "https://doi.org/10.1051/0004-6361/202555855",
    "sgr_1806_20": "https://swift.gsfc.nasa.gov/results/publist/Palmer_Nature_434_1107_2005.pdf",
    "sgr_j1935_2154": "https://arxiv.org/abs/2005.11178",
    "nova_rs_ophiuchi": "https://arxiv.org/abs/2205.03232",
    "nova_t_coronae_borealis": "https://arxiv.org/abs/2607.15245",
}
WATCH_IDS = {
    "bh_m87", "quasar_3c273", "sgr_1806_20", "sgr_j1935_2154", "nova_rs_ophiuchi",
    "nova_t_coronae_borealis", "sn1987a", "crab_nebula", "cas_a", "tycho_snr",
    "sn1006", "kepler_snr", "crab_pulsar", "milky_way", "vela_pulsar",
}
SGR_A_EVENT_RATE = {
    "mode": "POISSON", "ratePerDayMin": 1.0, "ratePerDayMax": 2.0,
    "referenceUrl": "https://arxiv.org/abs/2307.11821", "calibrated": True,
}


def event_rate_for(bid):
    """仅 Sgr A* 有文献日发生率；14 个活动对象为 WATCH，其余确定性对象无概率。"""
    if bid == "bh_sgr_a":
        return dict(SGR_A_EVENT_RATE)
    if bid in WATCH_IDS:
        return {"mode": "WATCH", "ratePerDayMin": None, "ratePerDayMax": None,
                "referenceUrl": WATCH_URLS.get(bid, ""), "calibrated": False}
    return None


def build(check_only=False):
    bodies = []
    for (bid,pid,pzh,pen,nzh,nen,btype,landable,metric,tkind,cat,pattern,base,swing,period,phase,fkind,prob,wind,pill,pkind,aliases,tags,skind,colors,details) in OBJECTS:
        scene = scene_colors(colors); scene["kind"] = skind
        short_zh, subtitle_zh = SHORT_LABELS.get(bid, ("", ""))
        body = {
            "bodyId": bid, "parentBodyId": pid, "parentNameZh": pzh, "parentNameEn": pen,
            "nameZh": nzh, "nameEn": nen, "bodyType": btype, "landable": landable,
            "primaryMetricLabel": metric, "temperatureKind": tkind, "locationName": nzh,
            "condition": "监测中", "temperatureC": 0, "highC": 0, "lowC": 0,
            "environmentPill": {"text": pill, "kind": pkind},
            "scene": scene,
            "forecast": [], "forecast15": [], "hourly": [],
            "details": [{"title": t, "value": v, "caption": c, "meterFraction": 0.5} for (t,v,c) in details],
            "advice": [],
            "climateSpec": None,
            "category": cat, "aliases": aliases, "tags": tags,
            "shortNameZh": short_zh, "subtitleZh": subtitle_zh,
            "extremeTemperatureK": base, "extremeHighK": base + abs(swing),
            "extremeLowK": base - abs(swing), "forecastKind": fkind,
            "specialSpec": {
                "pattern": pattern, "baseTempK": base, "swingK": abs(swing),
                "periodHours": period, "phaseOffset": phase,
                "extremeHighK": base + abs(swing), "extremeLowK": base - abs(swing),
                "forecastKind": fkind, "windText": wind, "pillText": pill, "pillKind": pkind,
                "periodKind": PERIOD_KINDS[bid],
                "orbitPeriodHours": ORBIT_PERIOD_HOURS.get(bid),
                "precessionPeriodHours": PRECESSION_PERIOD_HOURS.get(bid),
                "eventRate": event_rate_for(bid),
            },
        }
        bodies.append(body)
    out = {
        "schemaVersion": "2.0",
        "catalogId": "xinghou-special-v11",
        "defaultBodyId": bodies[0]["bodyId"],
        "bodies": bodies,
    }
    from build_environment_fields import apply_environment_fields
    out = apply_environment_fields(out)
    text = json.dumps(out, ensure_ascii=False, indent=1)
    if check_only:
        existing = io.open(OUT, encoding="utf-8").read() if os.path.exists(OUT) else ""
        if existing != text:
            print("catalog_special_v11.json 与重算结果不一致")
            return False
        print("special catalog --check OK")
        return True
    io.open(OUT, "w", encoding="utf-8").write(text)
    return True

if __name__ == "__main__":
    import sys
    check_only = "--check" in sys.argv[1:]
    ok = build(check_only=check_only)
    if check_only:
        raise SystemExit(0 if ok else 1)
    if ok:
        print("wrote", OUT)
