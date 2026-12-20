package uz.lexsim.app.lab

enum class Speech(val label: String) {
    UZ("узбекский, коротко"),
    UZ_LONG("узбекский, рассказ"),
    RU("русский, коротко"),
    RU_LONG("русский, рассказ"),
    MIXED("смешанная речь"),
}

class Prompt(val id: String, val speech: Speech, val text: String)

/** Что прочитать вслух. Фразы придуманы для проверки, это не юридические ответы. */
val prompts: List<Prompt> = mapOf(
    Speech.UZ to listOf(
        "Ish haqimni uch haftadan beri berishmayapti, nima qilishim kerak?",
        "Meni ogohlantirmasdan ishdan boʻshatishdi, bunga haqqi bormi?",
        "Mehnat shartnomasi tuzmasdan ishlayapman, huquqlarim himoyalanganmi?",
        "Yiliga necha kun taʼtil olishim mumkin?",
        "Uy egasi ijara haqini oʻz xohishi bilan oshirdi.",
        "Ijara shartnomasini notariusda tasdiqlash shartmi?",
        "Erim aliment toʻlamayapti, qayerga murojaat qilaman?",
        "Ajrashganda uy qanday boʻlinadi?",
        "Doʻkon buzuq telefonni qaytarib olmayapti.",
        "Isteʼmolchi sifatida pulimni qaytarib olsam boʻladimi?",
        "Pensiyaga chiqish uchun necha yil ish staji kerak?",
        "Bola uchun nafaqa olishga qanday hujjatlar kerak?",
        "Yakka tartibdagi tadbirkor boʻlib qanday roʻyxatdan oʻtaman?",
        "Homiladorligim sababli ishga olishmadi.",
        "Qoʻshnim uyimni suv bostirdi, zararni kim toʻlaydi?",
    ),
    Speech.UZ_LONG to listOf(
        "Men xususiy korxonada toʻrt yildan beri ishlayman. Sentabr oyida boshligʻimiz ishlar yomonlashganini aytib, " +
            "hammaning maoshini kamaytirdi. Hech qanday hujjat berishmadi. Noyabr oyida esa umuman pul toʻlashmadi. " +
            "Ariza yozdim, lekin kotiba qabul qilmadi. Endi oʻz xohishing bilan ishdan boʻsha deyishyapti. " +
            "Ikkita farzandim va kreditim bor. Pulimni qanday qaytarib olaman?",
        "Erim bilan oʻtgan yili ajrashganmiz, oʻgʻlimiz yetti yoshda. Sud aliment tayinlagan, lekin u har oy toʻlamaydi. " +
            "Rasmiy ishim yoʻq deydi, aslida esa taksi haydaydi. Sud ijrochisi bir marta keldi va boshqa javob bermayapti. " +
            "Oʻtgan oylar uchun qarzni undirib olsam boʻladimi?",
        "Ikki oy oldin doʻkondan muzlatkich sotib oldim. Uch haftadan keyin u ishlamay qoldi. Usta kelib, " +
            "kompressori buzilgan, tuzatish bir yarim oy davom etadi dedi. Doʻkon almashtirib berishni xohlamayapti. " +
            "Chek va kafolat taloni bor. Yangisini talab qilishga haqqim bormi?",
        "Onam bahorda pensiyaga chiqdi, lekin ish stajining bir qismini hisobga olishmadi. U mustaqillikdan oldin " +
            "jamoa xoʻjaligida ishlagan, hujjatlar esa arxivda yonib ketgan. Birga ishlagan ikkita dugonasi bor va " +
            "ular guvohlik berishga tayyor. Guvohlarning soʻzi stajni tasdiqlash uchun yetarlimi?",
        "Bir yildan beri kvartirada ijarada yashaymiz, shartnoma ikki yilga tuzilgan. Kecha uy egasi qoʻngʻiroq qilib, " +
            "bir hafta ichida chiqib ketinglar, uyni sotyapman dedi. Bizning ikkita yosh bolamiz bor, qish kuni " +
            "qayerga boramiz? U bizni shunday chiqarib yubora oladimi?",
    ),
    Speech.RU to listOf(
        "Мне не платят зарплату уже третью неделю, что делать?",
        "Хозяин квартиры поднял плату посреди договора.",
        "Магазин не принимает обратно бракованный телефон.",
    ),
    Speech.RU_LONG to listOf(
        "Моя мама вышла на пенсию весной, но часть её рабочего стажа не засчитали. Она работала в колхозе ещё " +
            "до независимости, и документы сгорели при пожаре в архиве. Живы две её подруги, которые работали " +
            "вместе с ней и готовы это подтвердить. Подойдут ли показания свидетелей?",
        "Мы с мужем развелись в прошлом году, у нас остался общий сын, ему семь лет. Суд назначил алименты, но бывший " +
            "муж платит не каждый месяц. Он говорит, что официально не работает, хотя я знаю, что он водит такси. " +
            "Можно ли взыскать долг за все прошлые месяцы?",
    ),
    Speech.MIXED to listOf(
        "Начальник ish haqimni bermayapti, что мне делать?",
        "Uy egasi договорни bekor qildi, имеет право?",
        "Aliment uchun qaysi судга murojaat qilaman?",
        "Мне нужна справка для пенсии, qayerdan olaman?",
        "Magazin возвратни qabul qilmayapti, чек бор.",
    ),
).flatMap { (speech, texts) ->
    texts.mapIndexed { index, text -> Prompt("${speech.name.lowercase()}-${"%02d".format(index + 1)}", speech, text) }
}
