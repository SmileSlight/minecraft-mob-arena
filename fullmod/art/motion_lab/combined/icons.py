"""Original line icons for attacks where the only fallback was a cuboid UV atlas."""
import base64
from batch1.viewer import _GLYPHS
PATHS={
    **_GLYPHS,
    'spear':'M6 34 27 13M5 29l6 6M18 18l4 4M24 9l12-5-5 12-8 1zM36 4 23 17',
    'jaw':'M5 7 14 10 20 8 26 10 35 7 31 24 26 30 24 18H16L14 30 9 24ZM8 30l5 6h14l5-6',
    'horn':'M4 6Q4 25 15 16L20 12 25 16Q36 25 36 6Q40 25 28 26L24 35H16L12 26Q0 25 4 6ZM13 22 17 24M27 22 23 24',
    'claw':'M5 31Q13 9 16 5L17 14ZM13 34Q20 13 25 6L25 15ZM23 36Q30 17 35 12L34 22Z',
    'sting':'M5 35 17 14 24 16 26 23ZM11 25l-4-2 10-9M24 16l8-8M21 10l6-6M30 20l6-6M6 8l5 5',
    'wing':'M4 9Q19 12 25 19L36 8Q33 26 19 34L20 27 10 29 14 23 7 20 12 18ZM13 20 22 22 30 16',
    'tear':'M20 4C14 12 8 18 8 24A12 12 0 0 0 32 24C32 18 26 12 20 4ZM13 25Q14 31 21 31M30 8l5-3M31 12h5',
    'eye':'M3 20Q20 0 37 20Q20 40 3 20ZM14 20A6 6 0 1 1 26 20 6 6 0 1 1 14 20M20 4V8M20 32V36M5 9l4 4M35 9l-4 4',
    'skull':'M6 23V12L12 6H28L34 12V23L29 26 28 34H12L11 26ZM11 16l6 2v4h-6ZM29 16l-6 2v4h6ZM17 29v5M23 29v5',
    'gel':'M6 12 20 5 34 12V29L20 36 6 29ZM6 12 20 19 34 12M20 19V36M11 21v3M28 21v3M14 28v1',
}
ATTACK={
    'pillager':('bolt','#edb86d'),'spider_jockey':('bow','#d6a7ff'),
    'skeleton_horse_rider':('spear','#a9eef5'),'killer_rabbit':('jaw','#ffb099'),
    'panda':('fist','#ded9bc'),'ravager':('horn','#f4c58d'),
    'ender_dragon':('fire','#d296ff'),'ender_dragon_grounded':('jaw','#d296ff'),
    'bee':('sting','#ffd16a'),'phantom':('wing','#b4e1ff'),'ghast':('tear','#ffe7da'),
    'guardian':('eye','#6ee6cc'),'elder_guardian':('eye','#efce99'),'wither':('skull','#c6a5e8'),
    'slime':('gel','#a1ed93'),'magma_cube':('gel','#ff9957'),'spider':('jaw','#ff817d'),
    'cave_spider':('jaw','#a4d578'),'silverfish':('claw','#cddce6'),
}
def icon(hero):
    glyph,color=ATTACK[hero]
    svg=(f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 40 40" width="96" height="96">'
         f'<rect x="1" y="1" width="38" height="38" rx="5" fill="#10212e" stroke="{color}" stroke-opacity=".6"/>'
         f'<path d="{PATHS[glyph]}" fill="none" stroke="{color}" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"/></svg>')
    return 'data:image/svg+xml;base64,'+base64.b64encode(svg.encode()).decode()
