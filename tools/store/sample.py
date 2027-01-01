"""Made-up study data for the store screenshots (.github/workflows/store.yml).

  python3 tools/store/sample.py ios en       launch arguments, one per line
  python3 tools/store/sample.py android ar   shared_prefs/ab.xml
"""
import datetime as dt
import json
import sys
from xml.sax.saxutils import escape

platform, lang = sys.argv[1:3]
ar = lang == 'ar'
today = dt.date.today()
def t(en, a): return a if ar else en

lectures = [
    (t('Calculus 1', 'تفاضل وتكامل 1'), '304', [1, 3, 5], 9, 0),
    (t('English 101', 'لغة إنجليزية 101'), '112', [1, 3, 5], 11, 0),
    (t('Data Structures', 'تراكيب البيانات'), '515', [2, 4], 10, 0),
    (t('Physics Lab', 'مختبر فيزياء'), '021', [2, 4], 12, 30),
]
plan = [
    (t('Midterm exam', 'امتحان منتصف الفصل'), lectures[0][0], 'exam', 3),
    (t('Lab report', 'تقرير المختبر'), lectures[3][0], 'assignment', 5),
    (t('Quiz: stacks and queues', 'اختبار قصير: المكدسات والطوابير'), lectures[2][0], 'exam', 8),
    (t('Essay, first draft', 'المقال، المسودة الأولى'), lectures[1][0], 'assignment', 12),
]
absences = [(lectures[0][0], 7, 2), (lectures[1][0], 7, 1), (lectures[2][0], 5, 3), (lectures[3][0], 3, 0)]
decks = [
    (t('Data Structures', 'تراكيب البيانات'), [
        (t('Stack', 'المكدس'), t('Last in, first out', 'الأخير دخولاً هو الأول خروجاً')),
        (t('Queue', 'الطابور'), t('First in, first out', 'الأول دخولاً هو الأول خروجاً')),
        (t('Binary search', 'البحث الثنائي'), 'O(log n)')]),
    (t('Biology terms', 'مصطلحات الأحياء'), [
        (t('Mitochondria', 'الميتوكندريا'), t('Makes energy for the cell', 'تنتج الطاقة للخلية')),
        (t('Ribosome', 'الرايبوسوم'), t('Builds proteins', 'يبني البروتينات'))]),
]
minutes = [75, 50, 95, 60, 80, 45, 110, 65, 90, 70]
log = {str(today - dt.timedelta(days=i)): {lectures[i % 4][0]: m // 2, lectures[(i + 1) % 4][0]: m - m // 2} for i, m in enumerate(minutes)}

J = lambda v: json.dumps(v, ensure_ascii=False)
lec = [dict(id=f'l{i}', subject=s, hall=h, days=d, hour=hh, minute=mm, enabled=True) for i, (s, h, d, hh, mm) in enumerate(lectures)]
absent = [dict(id=f'a{i}', name=n, limit=l, missed=m) for i, (n, l, m) in enumerate(absences)]
cards = [dict(id=f'd{i}', name=n, cards=[dict(id=f'c{i}{j}', front=f, back=b) for j, (f, b) in enumerate(c)]) for i, (n, c) in enumerate(decks)]

if platform == 'ios':
    ref = dt.datetime(2001, 1, 1)
    items = [dict(id=f'p{i}', title=a, course=c, kind=k, done=False,
                  due=(dt.datetime.combine(today + dt.timedelta(days=n), dt.time(9)) - ref).total_seconds()) for i, (a, c, k, n) in enumerate(plan)]
    for key, v in (('ab.lectures', lec), ('ab.planner', items), ('ab.absences', absent), ('ab.flashcards', cards), ('ab.study.log', log)):
        print('-' + key)
        print('<' + J(v).encode().hex() + '>')
    for k, v in (('ab.home.hidden', 'online'), ('ab.final.have', '34'), ('ab.final.outOf', '50'), ('ab.final.weight', '50'), ('ab.final.target', '70'),
                 ('ab.terms.accepted.v2', 'YES'), ('noSplash', 'YES'), ('AppleLanguages', f'({lang})'), ('AppleLocale', 'ar_JO' if ar else 'en_US'), ('ab.language', lang)):
        print('-' + k)
        print(v)
else:
    items = [dict(id=f'p{i}', title=a, course=c, kind=k, due=str(today + dt.timedelta(days=n)), done=False) for i, (a, c, k, n) in enumerate(plan)]
    strings = {'lectures': J(lec), 'planner': J(items), 'absences': J(absent), 'flashcards': J(cards), 'study.log': J(log), 'home.hidden': 'online', 'language': lang,
               'final.have': '34', 'final.outOf': '50', 'final.weight': '50', 'final.target': '70'}
    print("<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>")
    for k, v in strings.items():
        print(f'    <string name="{k}">{escape(v, {chr(34): "&quot;"})}</string>')
    print('    <boolean name="terms.accepted.v2" value="true" />\n</map>')
