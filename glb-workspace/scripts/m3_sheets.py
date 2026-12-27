"""Contact sheets for the Milestone 3 review.   m3_sheets.py MILESTONE_DIR [EARLIER_VERSION_DIR]"""
import sys, os
from PIL import Image, ImageDraw, ImageFont
M = os.path.abspath(sys.argv[1]); R = os.path.dirname(os.path.dirname(os.path.abspath(__file__))); f = ImageFont.load_default(24)
def cell(p, w, h, t):
    i = Image.open(p).convert('RGB'); s = max(w / i.width, h / i.height); i = i.resize((round(i.width * s), round(i.height * s)), Image.LANCZOS); x, y = (i.width - w) // 2, (i.height - h) // 2; i = i.crop((x, y, x + w, y + h)); ImageDraw.Draw(i).text((14, 12), t, fill='white', font=f, stroke_width=2, stroke_fill=(30, 45, 60)); return i
def sheet(out, cols, w, h, items):
    S = Image.new('RGB', (w * cols, h * -(-len(items) // cols)), (77, 107, 126)); [S.paste(cell(p, w, h, t), (w * (i % cols), h * (i // cols))) for i, (p, t) in enumerate(items)]; S.save(f'{M}/{out}.jpg', quality=91)
m = lambda d: (lambda n, t: (f'{M}/{d}/{n}.png', t)); v, e, p, t = m('views'), m('expressions'), m('poses'), m('topology'); c = lambda n, l: (f'{R}/designs/AB_selected/{n}.png', l); b = lambda n, l: (f'{R}/milestones/M2_body_v1/previews/{n}.png', l)
sheet('sheet_1_model', 4, 600, 720, [v('front', 'Front'), v('three_quarter', 'Three-quarter'), v('side', 'Side'), v('back', 'Back')])
sheet('sheet_2_vs_concept', 3, 700, 700, [c('face_front', 'Approved A+B concept'), v('happy_front', 'Milestone 3, happy'), v('face_front', 'Milestone 3, neutral'), c('face_three_quarter', 'Approved A+B concept'), v('happy_three_quarter', 'Milestone 3, happy'), v('face_three_quarter', 'Milestone 3, neutral')])
sheet('sheet_3_vs_milestone_2', 4, 600, 720, [b('front', 'Milestone 2'), v('front', 'Milestone 3'), b('side', 'Milestone 2'), v('side', 'Milestone 3')])
sheet('sheet_4_expressions', 4, 560, 560, [e('neutral', 'Neutral'), e('happy', 'Happy'), e('smile', 'Closed smile'), e('sad', 'Sad'), e('angry', 'Angry'), e('surprised', 'Surprised'), e('half_blink', 'Blink, halfway'), e('eyes_closed', 'Eyes closed'), e('wink', 'Wink'), e('mouth_open', 'Mouth open'), e('mouth_closed_side', 'Mouth closed, side'), e('mouth_open_side', 'Mouth open, side')])
sp = m('speech'); N5 = (('A', 'A  as in "far": tall, open'), ('E', 'E  as in "bed": half open, wide'), ('I', 'I  as in "see": wide, teeth together'), ('O', 'O  as in "go": round ring'), ('U', 'U  as in "too": small pucker'))
sheet('sheet_5_speech', 6, 460, 460, [sp('neutral_front', 'Closed (M, B, P)')] + [sp(f'viseme_{k}_front', t) for k, t in N5] + [sp('neutral_side', 'From the side')] + [sp(f'viseme_{k}_side', k) for k, t in N5] + [e('neutral', 'Whole face')] + [e('viseme_' + k, k) for k, t in N5])
sheet('sheet_8_speech_with_moods', 4, 560, 560, [sp('say_A_happy', 'Saying A, happy'), sp('say_I_happy', 'Saying I, happy'), sp('say_O_sad', 'Saying O, sad'), sp('say_E_angry', 'Saying E, angry')])
if len(sys.argv) > 2:
    O = os.path.abspath(sys.argv[2]); a_, b_ = os.path.basename(O)[-2:], os.path.basename(M)[-2:]; o = lambda n, l: (f'{O}/expressions/{n}.png', l); FE = (('neutral', 'Neutral'), ('happy', 'Happy'), ('sad', 'Sad'), ('angry', 'Angry'))
    sheet('sheet_9_expressions_before_after', 4, 600, 600, [o(n, f'{t}, {a_}') for n, t in FE] + [e(n, f'{t}, {b_}') for n, t in FE])
    sheet('sheet_10_speech_before_after', 5, 520, 520, [o('viseme_' + k, f'{k}, {a_}') for k in 'AEIOU'] + [e('viseme_' + k, f'{k}, {b_}') for k in 'AEIOU'])
sheet('sheet_6_head_and_arms', 4, 560, 560, [p('turn_left', 'Head turned to its left'), p('turn_right', 'Head turned to its right'), p('nod_down', 'Nod down'), p('nod_up', 'Look up'), p('tilt', 'Head tilt'), p('overhead_front', 'Arms overhead'), p('overhead_three_quarter', 'Arms overhead'), p('climb', 'Climbing'), p('overhead_cheek_front', 'Cheek clearance, front'), p('overhead_cheek_back', 'Cheek clearance, back'), p('fall', 'Falling'), v('happy_body', 'Happy, standing')])
sheet('sheet_7_topology', 4, 600, 600, [t('face_front', 'Face'), t('face_three_quarter', 'Face, three-quarter'), t('face_happy', 'Happy'), t('mouth_side', 'Mouth open, side'), t('eye_open', 'Eyelids open'), t('eye_closed', 'Eyelids closed'), t('mouth_closed', 'Lips closed'), t('mouth_open', 'Jaw open')])
