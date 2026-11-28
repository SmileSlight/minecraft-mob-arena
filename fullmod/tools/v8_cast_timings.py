"""Final v8 author pass: real short startup and cosmetic recovery, in 20 Hz ticks.

Call apply(catalog['professions']) after v8_roles_a..f. This module never writes files.
Existing charge/channel/area.delay owns its wait. Mobility remains immediate and
recovery does not lock walking or authorize any additional damage.
"""

TIMINGS = {
    'bee': {'dust':(3,5),'wingbeat':(0,4),'flower':(3,4),'sting':(5,7)},
    'blaze': {'salvo':(2,4),'updraft':(1,3),'stoke':(1,3),'furnace':(0,7)},
    'cave_spider': {'pinch':(3,5),'burrow':(0,3),'sac':(0,5),'mine':(4,6)},
    'charged_creeper': {'spark':(0,6),'leap':(0,4),'defuse':(1,3),'overload':(0,8)},
    'chicken_jockey': {'lunge':(0,4),'rend':(3,4),'ironhide':(1,3),'carrion':(3,6)},
    'creeper': {'spark':(0,6),'leap':(1,3),'defuse':(1,3),'overload':(0,8)},
    'drowned': {'tines':(0,5),'riptide':(0,4),'shore':(2,4),'surge':(0,6)},
    'elder_guardian': {'ray':(0,5),'reef':(3,5),'warding_tide':(1,3),'sanctum':(4,6)},
    'ender_dragon': {'breath':(0,6),'landed_jaws':(5,7),'sweep':(3,6),'seam':(3,6),'glide':(0,4),'cloud':(0,6)},
    'enderman': {'ambush':(0,4),'borrow':(1,3),'hurl':(3,5),'afterimage':(0,4),'return_image':(0,3),'court':(4,7),'frenzy_step':(0,4)},
    'ghast': {'tear':(4,6),'feint':(0,4),'updraft':(2,4),'salvo':(0,6)},
    'guardian': {'thread':(0,5),'flick':(3,5),'scale':(1,3),'prism':(3,6)},
    'iron_golem': {'uppercut':(4,7),'poppy':(3,6),'repair':(1,3),'watch':(0,8)},
    'killer_rabbit': {'roll':(0,5),'nap':(3,5),'sneeze':(0,4),'grove':(4,6)},
    'magma_cube': {'splash':(0,7),'spring':(0,4),'vent':(2,5),'caldera':(4,7)},
    'mutant_zombie': {'lunge':(0,8),'rend':(4,7),'ironhide':(0,4),'carrion':(0,9)},
    'panda': {'roll':(0,4),'nap':(2,4),'sneeze':(3,5),'grove':(4,6)},
    'phantom': {'climb':(1,3),'dive':(0,5),'bank':(0,4),'flyby':(0,7)},
    'piglin': {'bolt':(3,5),'barter':(1,3),'warrant':(4,6),'payout':(4,7),'bargain_bolt':(3,5),'bargain_ward':(1,3),'bargain_pearl':(0,4)},
    'piglin_brute': {'axe':(4,7),'stamp':(3,6),'stride':(1,3),'fervor':(3,6)},
    'pillager': {'powder_bolt':(3,5),'smokescreen':(3,5),'quick_slide':(0,4),'curtain_salvo':(0,6)},
    'ravager': {'uppercut':(4,7),'poppy':(3,6),'repair':(1,3),'watch':(0,8)},
    'silverfish': {'gnaw':(0,6),'sidetrack':(3,5),'masonry':(0,6),'fault':(3,6)},
    'skeleton': {'shaft':(3,5),'shove':(0,4),'draw':(1,3),'palisade':(0,6)},
    'skeleton_horse_rider': {'edge':(3,6),'scabbard':(1,3),'sidestep':(0,4),'sentence':(0,7)},
    'slime': {'bank_shot':(3,5),'body_slam':(0,6),'springboard':(3,4),'quiver':(0,6)},
    'spider': {'pounce':(0,5),'spool':(3,5),'molt':(0,4),'snare':(0,7)},
    'spider_jockey': {'shaft':(3,5),'shove':(2,4),'draw':(0,4),'palisade':(3,6)},
    'stray': {'fletch':(3,5),'iceblind':(3,5),'snowshoe':(3,5),'thaw':(0,6)},
    'warden': {'tap':(3,6),'listen':(3,5),'pursue':(1,3),'sonic':(0,8)},
    'wither': {'skull':(3,5),'chorus_skull':(3,5),'brand':(3,5),'ward':(1,3),'chorus_break':(2,4),'storm':(2,4)},
    'wither_skeleton': {'edge':(4,7),'sidestep':(0,4),'scabbard':(0,4),'sentence':(0,8)},
    'zombie': {'lunge':(3,6),'rend':(0,7),'ironhide':(1,3),'carrion':(0,7)},
    'zombified_piglin': {'sword':(3,6),'rally':(2,5),'drag':(3,5),'warrant':(3,6)},
}

MOBILITY = {'blink','blink_strike','recoil','dash'}


def apply(professions):
    """Annotate all manually cast skills, including new variants; preserve explicit author choices."""
    for hero_id, hero in professions.items():
        for skill_id, skill in hero.get('skills', {}).items():
            if skill.get('trigger', 'cast') not in {'cast', 'variant'}:
                # Internal follow-ups can copy their parent's presentation, but never queue a second cast.
                for field in ('castWindup', 'castRecovery', 'castAim'):
                    skill.get('presentation', {}).pop(field, None)
                continue
            area = skill.get('area', {})
            effects = skill.get('effects', [])
            movement = bool(skill.get('travel')) or any(e.get('type') in MOBILITY for e in effects)
            cleanse = any(e.get('type')=='cleanse' and e.get('target','self')=='self'
                          and e.get('key','debuff') in {'control','debuff','all'} for e in effects)
            waiting = bool(skill.get('charge')) or bool(skill.get('channel')) or area.get('delay', 0) > 0
            offensive = any(e.get('type') in {'damage','chain_damage','execute','pull','knockback'} for e in effects)
            fallback = (3, 5) if area or offensive else (1, 3)
            windup, recovery = TIMINGS.get(hero_id, {}).get(skill_id, fallback)
            if waiting or movement or cleanse:
                windup = 0
            else:
                windup = min(1,windup)
            presentation = skill.setdefault('presentation', {})
            presentation['castWindup'] = windup
            presentation.setdefault('castRecovery', recovery)
            presentation.setdefault('castAim', 'accept')
