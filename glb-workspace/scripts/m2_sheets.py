"""Contact sheets for the Milestone 2 review.   m2_sheets.py MILESTONE_DIR"""
import sys, os
from PIL import Image, ImageDraw, ImageFont
M = os.path.abspath(sys.argv[1]); R = os.path.dirname(os.path.dirname(os.path.abspath(__file__))); f = ImageFont.load_default(24)
def cell(p, w, h, t):
    i = Image.open(p).convert('RGB'); s = max(w / i.width, h / i.height); i = i.resize((round(i.width * s), round(i.height * s)), Image.LANCZOS); x, y = (i.width - w) // 2, (i.height - h) // 2; i = i.crop((x, y, x + w, y + h)); ImageDraw.Draw(i).text((14, 12), t, fill='white', font=f, stroke_width=2, stroke_fill=(30, 45, 60)); return i
def sheet(out, cols, w, h, items):
    S = Image.new('RGB', (w * cols, h * -(-len(items) // cols)), (77, 107, 126)); [S.paste(cell(p, w, h, t), (w * (i % cols), h * (i // cols))) for i, (p, t) in enumerate(items)]; S.save(f'{M}/{out}.jpg', quality=91)
m = lambda d: (lambda n, t: (f'{M}/{d}/{n}.png', t)); p, q, t = m('previews'), m('poses'), m('topology'); c = lambda n, l: (f'{R}/designs/AB_selected/{n}.png', l)
sheet('sheet_1_model', 4, 620, 744, [p('front', 'Front'), p('three_quarter', 'Three-quarter'), p('side', 'Side'), p('back', 'Back')])
sheet('sheet_2_vs_concept', 4, 560, 672, [c('front', 'Approved A+B concept'), c('three_quarter', 'Concept'), c('side', 'Concept'), c('back', 'Concept'), p('concept_pose_front', 'Milestone 2 body, same pose'), p('concept_pose_three_quarter', 'Milestone 2'), p('concept_pose_side', 'Milestone 2'), p('concept_pose_back', 'Milestone 2')])
sheet('sheet_3_poses', 5, 480, 576, [q('overhead_front', 'Overhead reach'), q('overhead_back', 'Overhead, back'), q('elbows', 'Bent elbows'), q('knees', 'Bent knees'), q('crouch', 'Crouch'), q('climb_front', 'Climbing'), q('climb_back', 'Climbing, back'), q('descend', 'Descending'), q('fall', 'Falling'), q('land', 'Landing'), q('tail_up', 'Tail up'), q('tail_side', 'Tail sideways (from above)'), q('tail_s', 'Tail S-curve (from above)'), q('grip', 'Hand gripping'), q('foot_flex', 'Feet flexed')])
sheet('sheet_4_topology', 4, 600, 600, [t('front', 'Front'), t('three_quarter_back', 'Back'), t('side', 'Side'), t('shoulder_front', 'Shoulder'), t('shoulder_overhead', 'Shoulder, arm raised'), t('elbow', 'Elbow'), t('knee', 'Knee'), t('crouch_hips', 'Hips and knees, crouching'), t('hand_back', 'Hand, back'), t('hand_palm', 'Hand, palm'), t('foot', 'Foot'), t('tail_root', 'Tail root')])
