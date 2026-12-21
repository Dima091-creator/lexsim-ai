"""Собирает hints.json: подсказки поиска для частых вопросов граждан.

rules: регулярное выражение проверяется по строке «вопрос строчными + вопрос после norm()»,
поэтому узбекские варианты пишутся латиницей без апострофов, русские кириллицей.
dictionary: начало русского слова -> узбекские слова из текста законов.
Запуск: python -I -X utf8 tools/import/make_hints.py
"""
import json
from pathlib import Path

LABOUR, HOUSING, CIVIL1, CIVIL2 = "lex:-6257288:", "lex:-106136:", "lex:-111189:", "lex:-180552:"
FAMILY, SHOP, PENSION, JOBS = "lex:-104720:", "lex:-4704:", "lex:-112314:", "lex:-5055690:"
TAX, OFFENCES, CONST = "lex:-4674902:", "lex:-97664:", "lex:-6445145:"


def at(act, *numbers):
    return [f"{act}m{n}" for n in numbers]


RULES = [
    (r"(student|talaba|студент).{0,55}(huquq|прав[ао])|(huquq|прав[ао]).{0,55}(student|talaba|студент)", at("lex:-5013007:", 47)),
    # Работа
    (r"(не плат|не выплат|задерж|невыплат).{0,30}(зарплат|заработн|деньг|оклад)|(зарплат|заработн|оклад).{0,40}(не плат|не выплат|не да|задерж|невыплат)|(maosh|oylik|ish haq\w*).{0,40}(kech|berm|tolam|tolan)|(kech|berm|tolam).{0,30}(maosh|oylik|ish haq)",
     at(LABOUR, 333, 253)),
    (r"(берем|декрет|homilador).{0,60}(увол|сокра|boshat|hayda|bekor)|(увол|сокра|boshat|hayda|bekor).{0,60}(берем|декрет|homilador)", at(LABOUR, 408, 163)),
    (r"(больнич|болел|болею|отпуск|kasal|tatil).{0,50}(увол|boshat|hayda)|(увол|boshat|hayda).{0,50}(больнич|болел|болею|в отпуске|kasal|tatil)", at(LABOUR, 163)),
    (r"без предупрежд\w* .{0,20}увол|(увол|сокра).{0,50}(предупре|срок|заранее|за сколько)|предупре.{0,40}(увол|сокра)|(boshat|bekor qil|qisqar).{0,60}(ogohlant|muddat|necha kun|qancha)|ogohlantir.{0,40}(boshat|hayda)", at(LABOUR, 165, 161)),
    (r"незаконн.{0,20}увол|восстанов.{0,20}работ|увол.{0,40}(обжал|суд|оспор)|(noqonuniy|asossiz|nohaq).{0,20}(ishdan|boshat)|ishga tiklan", at(LABOUR, 174, 560)),
    (r"увол|сокращени|ishdan (boshat|hayda|ketkaz)|shtat\w* qisqar", at(LABOUR, 161, 165)),
    (r"по собственн|сам.{0,10}уволить|хочу уволить|уйти с работы|(oz xohish|ozim|oz tashabbus).{0,30}(ishdan|bosha|ket)|ishdan (boshamoqchi|ketmoqchi)", at(LABOUR, 160)),
    (r"расч[её]т.{0,30}увольн|увольнени.{0,40}(выплат|расч|деньг)|(ishdan bosha|bekor qilin).{0,50}(hisob|pul|tolov)", at(LABOUR, 254, 172)),
    (r"сверхуроч|переработ|после работы.{0,20}оста|ish vaqtidan tashqari|ortiqcha ish", at(LABOUR, 262, 190)),
    (r"испытательн|sinov (muddat|davr)|dastlabki sinov", at(LABOUR, 130, 129)),
    (r"(сколько|длител|дней).{0,20}отпуск|отпуск.{0,40}(сколько|дней|длител|положен)|(necha kun|qancha).{0,20}tatil|tatil.{0,40}(necha|qancha|kun|davomiy)", at(LABOUR, 217, 214)),
    (r"декретн|отпуск по берем|homiladorlik.{0,15}tatil|tugish tatil|dekret", at(LABOUR, 404)),
    (r"(отказ|не бер|не взял|не прин).{0,30}(на работ|при[её]м)|ishga (olmad|olishm|qabul qilm)|ishga.{0,20}rad et", at(LABOUR, 119, 120)),
    (r"(удерж|вычет|вычит|штраф).{0,30}(зарплат|заработ)|(зарплат|заработ).{0,30}(удерж|вычет|вычит|штраф)|(ish haq|maosh|oylik).{0,30}(ushlab|jarima)", at(LABOUR, 270, 269)),
    (r"рабоч.{0,10}(недел|врем|часов)|сколько часов|ish vaqti|haftasiga necha soat", at(LABOUR, 182)),
    (r"(трудов|с работодател).{0,15}(спор|суд)|срок.{0,20}обращ.{0,10}суд|mehnat nizo", at(LABOUR, 560, 545)),
    # Жильё
    (r"(подн|повы|увелич).{0,30}(аренд|квартплат|плат\w* за (квартир|жиль))|аренд.{0,40}(подн|повы|увелич|дороже)|ijara.{0,40}(oshir|kotar|qimmat)|(oshir|kotar).{0,30}ijara", at(CIVIL2, 611)),
    (r"(хозя\w*|арендодат\w*|владел\w*).{0,50}(подн|повы|увелич)\w*.{0,20}(плат|цен|стоим)", at(CIVIL2, 611)),
    (r"(высел|выгон|выгна|освободить квартир|съехать|выставл).{0,60}|uydan (chiqar|hayda|kochir)|kochirib chiqar|kvartiradan (chiqar|hayda)", at(CIVIL2, 615, 616) + at(CONST, 47)),
    (r"(ремонт).{0,40}(аренд|квартир|сним|съ[её]м|хозя)|(аренд|сним|съ[её]м).{0,40}ремонт|(tamir).{0,40}(ijara|kvartira|uy)|ijara.{0,50}tamir", at(CIVIL2, 610)),
    (r"(расторг|прекрат|съехать|раньше срока).{0,30}аренд|аренд.{0,30}(расторг|прекрат|раньше срока)|ijara.{0,30}(bekor|muddatidan oldin|toxtat)", at(CIVIL2, 615)),
    (r"(продал|новый (хозя|собствен|владел)).{0,60}(аренд|квартир|жил|договор)|(снима|съ[её]мн|аренд).{0,40}(продал|продают)|(uy|kvartira).{0,30}(sotib yubor|sotildi|sotgan)|yangi (ega|mulkdor)", at(CIVIL2, 604)),
    (r"(снос|сносят|снести|изъят).{0,40}|uy.{0,30}(buzil|buzish|snos)|(buzilish|snos).{0,30}(uy|kompensatsiya)", at(HOUSING, 27) + at(CONST, 47)),
    (r"(договор|оформ).{0,20}аренд|аренд.{0,20}(договор|на какой срок)|ijara shartnoma", at(CIVIL2, 600, 612)),
    (r"аренд|снима\w+ (квартир|жиль|дом)|квартиросъ|ijara|kvartira", at(CIVIL2, 600, 605, 607)),
    (r"задаток|zakalat|залог за квартир", at(CIVIL1, 311, 312)),
    # Семья
    (r"(размер|сколько|какой|процент).{0,40}алимент|алимент.{0,40}(размер|сколько|процент|на одного|на двух|дет)|aliment.{0,40}(miqdor|qancha|necha|foiz|bola)|(qancha|necha|miqdor).{0,20}aliment", at(FAMILY, 99, 96)),
    (r"алимент.{0,40}(долг|задолж|не плат)|(не плат|долг|задолж).{0,20}алимент|aliment.{0,40}(tolam|qarz|kech)", at(FAMILY, 142, 116, 139)),
    (r"алимент|aliment", at(FAMILY, 96, 99, 136)),
    (r"(развод|развес).{0,50}(берем|младен|новорожд|грудн)|(берем).{0,50}развод|(homilador).{0,60}ajra|ajra.{0,60}homilador", at(FAMILY, 39)),
    (r"(разде|дел[иея]т|поделить|подел).{0,40}(имуществ|квартир|дом|машин)|(имуществ).{0,40}(развод|супруг|раздел)|(mol mulk|mulk|uy|mashina).{0,40}(bolin|bolish|taqsim|ajra)|(bolin|bolish).{0,30}mulk", at(FAMILY, 27, 23)),
    (r"(добрачн|до брака|подар|наследств).{0,50}(развод|имуществ|супруг|квартир|делит)|(nikohgacha|nikohdan oldin|meros|hadya|sovga).{0,50}(mulk|uy|ajra|bolin)", at(FAMILY, 25)),
    (r"(как|хочу|подать|процедур|порядок).{0,20}развод|развест|расторг.{0,10}брак|ajrash|nikoh\w* (bekor|ajrat)", at(FAMILY, 38, 40, 42)),
    (r"(с кем|кому).{0,30}(оста|реб[её]н)|реб[её]н\w*.{0,30}(останет|прожив)|bola.{0,30}(kim bilan|kimda|qol)", at(FAMILY, 44)),
    # Покупки
    (r"(брак|сломал|дефект|неисправ|не работа|слом|некачеств|испорч).{0,60}(товар|телефон|техник|вещ|магазин|продав|купи|холодильник|стиральн|ноутбук|телевиз)|(товар|телефон|техник|вещ|купи|холодильник|стиральн|ноутбук|телевиз).{0,60}(брак|сломал|дефект|неисправ|не работа|слом|некачеств|испорч)|(nuqson|buzuq|buzil|sifatsiz|ishlamay|ishlamad).{0,60}(tovar|telefon|mahsulot|dokon|muzlat|televizor|noutbuk|sotib)|(tovar|telefon|mahsulot|muzlat|televizor|noutbuk|sotib ol).{0,60}(nuqson|buzuq|buzil|sifatsiz|ishlamay|ishlamad)", at(SHOP, 13, 14, 16)),
    (r"(не подош|размер|передумал|цвет|не понрав).{0,60}|(товар|вещ|одежд|обув|куртк|плать).{0,40}(вернут|возврат|обмен)|(вернут|возврат|обмен).{0,40}(товар|вещ|одежд|обув|куртк|плать|магазин)|(tovar|kiyim|oyoq kiyim|kurtka).{0,50}(almashtir|qaytar)|(almashtir|qaytar).{0,40}(tovar|kiyim|dokon)|(togri kelm|yoqmad|olchami)", at(SHOP, 18)),
    (r"гаранти|бесплатн.{0,10}ремонт|kafolat", at(SHOP, 15, 13)),
    (r"без чека|не да\w* чек|чек.{0,20}(не да|потеря|отказ)|(chek|kvitansiya).{0,20}(berm|yoq)", at(SHOP, 10)),
    (r"(интернет|онлайн|сайт|доставк).{0,40}(магазин|куп|заказ|товар)|(internet|onlayn|sayt).{0,40}(dokon|xarid|buyurtma|tovar)", at(SHOP, "28^1")),
    (r"навяз|обязыва\w* купить|дополнительн.{0,10}(услуг|страхов)|majburlab (sot|xizmat)|qoshimcha xizmat", at(SHOP, 21)),
    (r"(услуг|мастер|ремонт\w* сделал|подрядчик|ателье).{0,60}(плохо|не в срок|некачеств|затян)|(xizmat|usta).{0,50}(sifatsiz|kech|yomon)", at(SHOP, 19)),
    (r"прав\w* потребител|istemolchi", at(SHOP, 4, 13)),
    # Пенсия
    (r"(возраст|со скольк|во сколько лет|когда).{0,40}пенси|пенси.{0,40}(возраст|со скольк|во сколько лет|когда)|(necha yosh|yosh\w*).{0,40}pensiya|pensiya.{0,40}(necha yosh|yosh)", at(PENSION, 7)),
    (r"(не хват|мало|неполн|недостат).{0,20}(стаж)|стаж.{0,40}(не хват|мало|неполн|недостат)|staj.{0,40}(yetm|kam|toliq)", at(PENSION, 8, 29)),
    (r"(оформ|подать|куда|как получ|назнач).{0,40}пенси|пенси.{0,40}(оформ|подать|куда|документ|назнач)|pensiya.{0,40}(rasmiylash|murojaat|qayer|hujjat|tayinla|olish uchun)", at(PENSION, 43, 47)),
    (r"(отказ|обжал|не согла).{0,40}пенси|пенси.{0,40}(отказ|обжал|не согла)|pensiya.{0,40}(rad|shikoyat|norozi)", at(PENSION, 48)),
    (r"пенси.{0,40}(долг|не получал|за прошл|задерж|не выплат)|(не получал|задерж).{0,20}пенси|pensiya.{0,50}(olinm|olmad|otgan|kech)", at(PENSION, 59)),
    (r"(стаж).{0,40}(входит|учитыв|включ|считает|за границ)|(входит|учитыв|включ).{0,20}стаж|stajga.{0,20}(qosh|kir)|chet el.{0,30}staj", at(PENSION, 37, 40)),
    (r"перерасч[её]т.{0,20}пенси|пенси.{0,30}(перерасч|пересчит)|pensiya.{0,30}qayta hisob", at(PENSION, 49)),
    (r"пенси|pensiya", at(PENSION, 7, 43)),
    (r"безработ|пособи.{0,20}(по безраб|поиск)|биржа труда|ishsiz", at(JOBS, 44, 51, 52)),
    # Бизнес
    (r"самозанят|ozini ozi band", at(JOBS, 35, 36, 37)),
    (r"камеральн|kameral", at(TAX, 138)),
    (r"(налогов\w*|налог).{0,30}(аудит|провер)|(провер|аудит).{0,30}налог|soliq.{0,25}(audit|tekshir)", at(TAX, 140, 137)),
    (r"налог\w* (с|на) оборот|aylanmadan", at(TAX, 461, 462)),
    (r"(открыть|зарегистр|начать).{0,30}(ип\b|бизнес|предприним|дело)|(стать|быть) предпринимател|(yakka tartib|tadbirkor|biznes).{0,40}(royxat|och|bosh)", at(CIVIL1, 24) + at(CONST, 67)),
    (r"(незаконн).{0,20}провер|провер.{0,40}(бизнес|предприн|кафе|магазин)|(tadbirkor|biznes|dokon|kafe).{0,40}tekshir", at(OFFENCES, "241^2", "241^10")),
    (r"(принужд|заставл|вымога).{0,40}(спонсор|благотвор|мероприят)|homiylik.{0,30}(majbur)|majbur.{0,30}homiylik", at(OFFENCES, "241^4")),
    (r"неустойк|пен[яю] по договор|neustoyka", at(CIVIL1, 260, 326)),
    # Общие права
    (r"(вернуть|не возвра|не отда).{0,20}долг|занял.{0,30}деньг|расписк|qarz.{0,40}(qaytar|berm|tilxat)", at(CIVIL2, 732, 733, 736)),
    (r"шум\w*.{0,20}(сосед|ноч)|сосед.{0,30}шум|shovqin", at(OFFENCES, 192)),
    (r"срок исковой|исковая давность|davo muddati", at(CIVIL1, 150)),
]

DICTIONARY = """
студент=talaba taʼlim oluvchi|образован=taʼlim|стипенд=stipendiya
алимент=aliment undirish|аренд=ijara ijaraga|аванс=boʻnak|безработ=ishsiz ishsizlik|беремен=homilador homiladorlik|бесплатн=bepul
болезн=kasallik vaqtincha mehnatga qobiliyatsizlik|больничн=vaqtincha mehnatga qobiliyatsizlik|брак=nikoh|бракован=nuqsonli|бюджет=budjet
вернуть=qaytarish|верну=qaytarish|взыск=undirish|взятк=pora korrupsiya|возврат=qaytarish|возраст=yosh yoshga|вред=zarar|выбор=saylov
выгон=koʻchirish|выдел=ajratish|высел=koʻchirish koʻchirib chiqarish|выплат=toʻlash toʻlov|выходн=dam olish kuni|гарант=kafolat|граждан=fuqaro|груз=yuk
снима=ijaraga olish ijara shartnomasi|снял=ijaraga olish|съем=ijara|сдае=ijaraga berish|сдаё=ijaraga berish|плат=haq toʻlash|хозяин квартир=ijaraga beruvchi|продал=sotish mulk huquqi boshqa shaxsga oʻtganda|бракованн=nuqsonli|перестал=nuqson|слома=nuqson|дарен=hadya|декрет=homiladorlik tugʻish taʼtili|деньг=pul|денег=pul|дет=bola bolalar|ребен=bola|ребён=bola|договор=shartnoma|долг=qarz qarzdor|дом=uy|доставк=yetkazib berish|доход=daromad
жалоб=shikoyat|жен=xotin ayol|жиль=uy-joy turar joy|жил=uy-joy turar joy|завещан=vasiyat|задаток=zakalat|задатк=zakalat|задерж=kechiktirish ushlab turish|заём=qarz|займ=qarz|зарплат=ish haqi|заработн=ish haqi
защит=himoya|земл=yer uchastkasi|земель=yer uchastkasi|имуществ=mol-mulk mulk|инвалид=nogironlik|иск=daʼvo|испытательн=dastlabki sinov|качеств=sifat|квартир=kvartira turar joy uy-joy|коммунал=kommunal xizmatlar
компенсац=kompensatsiya qoplash|кредит=kredit|купи=sotib olish|куплен=sotib olingan|магазин=sotuvchi savdo|матер=ona|материн=onalik|моральн=maʼnaviy zarar|муж=er|наказан=jazo|налог=soliq|наследств=meros
насили=zoʻravonlik|начальник=rahbar ish beruvchi|недвижим=koʻchmas mulk|недостат=nuqson kamchilik|незаконн=qonunga xilof|неустойк=neustoyka|обжал=shikoyat qilish|обмен=almashtirish|обществен=jamoat|обязан=majburiyat
оплат=haq toʻlash|опек=vasiylik|отец=ota|отказ=rad etish|отпуск=taʼtil mehnat taʼtili|переработ=ish vaqtidan tashqari|пенси=pensiya|перевод=oʻtkazish|повы=oshirish|подня=oshirish|покуп=sotib olish xarid|покупател=xaridor isteʼmolchi|полици=ichki ishlar
пособи=nafaqa|потребител=isteʼmolchi|прав=huquq|предприним=tadbirkor tadbirkorlik|предупре=ogohlantirish|проверк=tekshiruv tekshirish|провер=tekshiruv|продав=sotuvchi|продаж=sotish|пропис=roʻyxatdan oʻtkazish|просроч=muddat oʻtgan
работ=ish mehnat|работник=xodim|работодател=ish beruvchi|развод=nikohdan ajratish|развест=nikohdan ajratish|раздел=boʻlish umumiy mol-mulk|размер=miqdor|расторг=bekor qilish|регистрац=roʻyxatdan oʻtkazish|ремонт=taʼmirlash
родител=ota-ona|самозанят=oʻzini oʻzi band qilgan|сверхуроч=ish vaqtidan tashqari ish|семь=oila|слом=buzilgan nuqson|снос=buzilish|собственн=mulkdor mulk|сокращ=xodimlar soni shtat oʻzgarganligi|сосед=qoʻshni|срок=muddat|стаж=ish staji|супруг=er-xotin|суд=sud
тендер=tender davlat xaridlari|товар=tovar|труд=mehnat|трудов=mehnat|увол=mehnat shartnomasini bekor qilish|уволь=mehnat shartnomasini bekor qilish|удерж=ushlab qolish|ущерб=zarar zararni qoplash|услуг=xizmat koʻrsatish|усынов=farzandlikka olish|учёб=oʻqish taʼlim
хозя=mulkdor ijaraga beruvchi|цена=narx|цены=narx|цену=narx|чек=chek kassa|школ=maktab taʼlim|штраф=jarima|штрафу=jarima|часов=soat ish vaqti|часы=soat ish vaqti|конституц=konstitutsiya|полиц=ichki ishlar|задержал=ushlab turish|арест=qamoqqa olish|личн=shaxsiy|адвокат=advokat|президент=prezident|выезд=chet elga|паспорт=pasport|конфликт=manfaatlar toʻqnashuvi|интерес=manfaat|родствен=qarindosh
"""

KEYWORDS = {
    "lex:-5013007:m47": "student talaba talabalar huquqlari oliy taʼlim universitet stipendiya akademik taʼtil",
    LABOUR + "m333": "maosh oylik kechikish kechiktirish berilmadi berishmayapti toʻlamayapti",
    LABOUR + "m253": "maosh oylik avans boʻnak qachon beriladi", LABOUR + "m161": "ishdan boʻshatish haydash qisqartirish",
    LABOUR + "m160": "oʻz xohishi bilan ishdan ketish ariza", LABOUR + "m165": "ishdan boʻshatish ogohlantirish necha kun oldin",
    LABOUR + "m174": "noqonuniy ishdan boʻshatish ishga tiklash", LABOUR + "m217": "necha kun taʼtil otpuska",
    LABOUR + "m262": "qoʻshimcha soat ortiqcha ish sverxurochka", LABOUR + "m404": "dekret",
    LABOUR + "m254": "ishdan boʻshaganda hisob-kitob pul", LABOUR + "m130": "sinov muddati ispitatelniy",
    CIVIL2 + "m611": "ijara haqini oshirish narx koʻtarish kvartira", CIVIL2 + "m615": "uydan chiqarish haydash kvartira ijara",
    CIVIL2 + "m610": "kvartira remont taʼmir kim qiladi", CIVIL2 + "m604": "uy sotildi yangi mulkdor ega",
    CIVIL2 + "m732": "qarz pul berdim qaytarmayapti", CIVIL2 + "m733": "tilxat qarz yozma",
    FAMILY + "m27": "ajrashish mol-mulk taqsimlash uy mashina", FAMILY + "m38": "ajrashish razvod", FAMILY + "m40": "ajrashish sud",
    FAMILY + "m99": "aliment qancha necha foiz bitta ikkita bola", FAMILY + "m39": "homilador xotin ajrashish",
    SHOP + "m13": "buzuq sifatsiz brak telefon mahsulot doʻkon", SHOP + "m14": "buzuq almashtirish necha kun doʻkon",
    SHOP + "m18": "kiyim oʻlchami toʻgʻri kelmadi qaytarish almashtirish doʻkon 10 kun", SHOP + "m15": "garantiya remont tuzatish",
    PENSION + "m7": "pensiya yoshi necha yoshda", PENSION + "m8": "staj yetmasa kam staj",
    PENSION + "m43": "pensiya rasmiylashtirish qayerga hujjat", PENSION + "m59": "pensiya olinmagan oʻtgan oylar",
    JOBS + "m35": "samozanyat roʻyxatdan oʻtish", TAX + "m138": "soliq tekshiruv bormay", TAX + "m140": "soliq tekshiruv oldindan xabar",
}


def main():
    dictionary = {}
    for pair in DICTIONARY.replace("\n", "|").split("|"):
        if pair.strip():
            ru, uz = pair.strip().split("=")
            dictionary[ru.replace("ё", "е")] = uz
    here = Path(__file__).resolve().parent
    result = {"keywords": KEYWORDS, "dictionary": dictionary,
              "rules": [{"pattern": pattern, "uids": uids} for pattern, uids in RULES]}
    (here / "hints.json").write_text(json.dumps(result, ensure_ascii=False, indent=1), encoding="utf-8", newline="\n")
    print(f"Правил: {len(RULES)}, слов: {len(dictionary)}")


if __name__ == "__main__":
    main()
