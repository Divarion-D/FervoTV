(function (root) {
  'use strict';

  var minute = 60000;
  var launch = Math.floor(Date.now() / (5 * minute)) * 5 * minute;
  var live = { src: 'assets/live.mp4' };
  var vod = {
    src: 'assets/demo.mp4',
    audio: [
      { id: 'original', label: 'Кинематографическая', src: 'assets/demo.mp4' },
      { id: 'ambient', label: 'Атмосферная', src: 'assets/demo-ambient.mp4' }
    ],
    subtitles: [
      { id: 'ru', label: 'Русские', language: 'ru', src: 'assets/demo-ru.vtt' }
    ]
  };

  function show(title, minutes, description) {
    return { title: title, minutes: minutes, description: description };
  }

  var channels = [
    {
      id: 'gran', number: 1, title: 'Грань света', category: 'Природа', glyph: 'mountain',
      initials: 'ГС', tone: 'amber', still: 'assets/hero.jpg', source: live,
      programmes: [
        show('Там, где горы касаются неба', 52, 'От первого света над хребтом до последних отблесков на воде. Путешествие к высокогорному озеру, где даже тишина меняется вместе с погодой.'),
        show('По следам северного ветра', 38, 'Зимняя экспедиция пересекает перевалы и наблюдает, как ветер меняет рельеф.'),
        show('Вода на высоте', 44, 'Что происходит с ледниковыми озёрами на протяжении года.'),
        show('Тропы без карты', 30, 'Проводники показывают старые пастушьи тропы у подножия гор.')
      ]
    },
    {
      id: 'kadr', number: 2, title: 'Кадр 24', category: 'Кино', glyph: 'film',
      initials: 'К24', tone: 'violet', still: 'assets/still-neon.jpg', source: { src: 'assets/live-neon.mp4' },
      programmes: [
        show('Ночной монтаж', 43, 'Монтажёр рассказывает, как ритм сцены меняется от единственного склеенного кадра.'),
        show('Плёнка и город', 57, 'Прогулка по улицам, которые изменило большое кино.'),
        show('До первого дубля', 24, 'Репетиции, свет и работа с актёрами на небольшой съёмочной площадке.')
      ]
    },
    {
      id: 'radius', number: 3, title: 'Радиус', category: 'Познание', glyph: 'orbit',
      initials: 'РД', tone: 'blue', still: 'assets/still-orbit.jpg', source: { src: 'assets/live-orbit.mp4' },
      programmes: [
        show('Сигналы из тишины', 62, 'Учёные на горной обсерватории отделяют космические сигналы от обычного шума.'),
        show('Как устроены спутники', 28, 'Разбираемся, что позволяет небольшому аппарату годами оставаться на орбите.'),
        show('Звёзды над горизонтом', 46, 'Астрофотограф собирает панораму ночного неба за одну ночь.')
      ]
    },
    {
      id: 'ritm', number: 4, title: 'Ритм улиц', category: 'Музыка', glyph: 'music',
      initials: 'РУ', tone: 'rose', still: 'assets/still-july.jpg', source: { src: 'assets/live-july.mp4' },
      programmes: [
        show('Живые сессии', 55, 'Музыканты записывают три композиции в студии с открытым двором.'),
        show('Пластинки и люди', 35, 'Истории трёх слушателей, которые сохранили свои первые пластинки.'),
        show('Квартал в ритме', 27, 'Музыка, которую можно услышать на улицах одного квартала.')
      ]
    },
    {
      id: 'meri', number: 5, title: 'Меридиан', category: 'Природа', glyph: 'compass',
      initials: 'М', tone: 'green', still: 'assets/still-coast.jpg', source: { src: 'assets/live-coast.mp4' },
      programmes: [
        show('Берег без спешки', 61, 'Полевой дневник наблюдений за приливами на скалистом берегу.'),
        show('Под крылом маяка', 26, 'Как устроен день смотрителя на краю небольшого острова.'),
        show('Соль и туман', 49, 'Сырой ветер, солёная вода и растения, которые живут у моря.')
      ]
    },
    {
      id: 'orbita', number: 6, title: 'Орбита: экспедиции за пределами привычных маршрутов', category: 'Познание',
      glyph: 'spark', initials: 'О', tone: 'gold', still: 'assets/still-desert.jpg', source: { src: 'assets/live-desert.mp4' },
      programmes: [
        show('Красные дюны на границе карты', 57, 'Полевые записи геологов, которые ищут следы древних рек в песках.'),
        show('Земля в разрезе', 48, 'Горные породы показывают, как менялся климат в течение тысячелетий.'),
        show('В поисках воды', 33, 'Дневник экспедиции по высохшему руслу.')
      ]
    },
    {
      id: 'polunoch', number: 7, title: 'Полночный экран', category: 'Кино', glyph: 'screen',
      initials: 'ПЭ', tone: 'violet', still: 'assets/still-forest.jpg', source: { src: 'assets/live-forest.mp4' },
      programmes: [
        show('Истории после заката', 64, 'Короткие фильмы из независимых студий о встречах в незнакомых городах.'),
        show('Ночь киномузыки', 32, 'Разговор с композитором о тишине, паузах и ритме.'),
        show('Сцена на окраине', 41, 'Небольшой кинотеатр в посёлке готовит фестиваль короткого метра.')
      ]
    },
    {
      id: 'tikho', number: 8, title: 'Тихая волна', category: 'Музыка',
      initials: 'ТВ', tone: 'green', source: live, programmes: []
    }
  ];

  var movies = [
    {
      id: 'pesok', title: 'Красный горизонт', genre: 'Фантастика', tone: 'amber', year: 2026, minutes: 104,
      poster: 'assets/poster-desert.jpg', still: 'assets/still-desert.jpg', source: vod,
      teaser: 'Перед бурей картограф ловит сигнал со станции, которая молчит уже много лет.',
      description: 'На краю пустыни картограф получает сигнал от своей станции, которая должна была замолчать много лет назад. До очередной бури у него есть сутки, чтобы добраться до источника.'
    },
    {
      id: 'neon', title: 'Последний трамвай', genre: 'Детектив', tone: 'blue', year: 2024, minutes: 96,
      poster: 'assets/poster-neon.jpg', still: 'assets/still-neon.jpg', source: vod,
      description: 'Инспектор транспортной службы ищет пассажира, исчезнувшего с последнего ночного рейса. Чем глубже он копает, тем чаще встречает людей, которые помнят одну и ту же остановку по-разному.'
    },
    {
      id: 'bereg', title: 'Свет на дальнем берегу', genre: 'Драма', tone: 'green', year: 2025, minutes: 112,
      poster: 'assets/poster-coast.jpg', still: 'assets/still-coast.jpg', source: vod,
      description: 'После долгого отсутствия Лида возвращается к прибрежному маяку, чтобы продать дом семьи. Неожиданное письмо заставляет её отложить отъезд до первого осеннего шторма.'
    },
    {
      id: 'pisma', title: 'Письма из города, которого нет на картах', genre: 'Драма', tone: 'rose', year: 2023, minutes: 88,
      source: vod,
      description: 'Почтальон находит коробку неотправленных писем и разыскивает их адресатов, двигаясь по старому плану города от улицы к улице.'
    }
  ];

  function episode(number, title, minutes, description) {
    return { number: number, title: title, minutes: minutes, description: description, source: vod };
  }

  var series = [
    {
      id: 'io', title: 'Станция «Ио»', genre: 'Фантастика', year: 2026, tone: 'violet',
      poster: 'assets/poster-orbit.jpg', still: 'assets/still-orbit.jpg',
      description: 'На исследовательской станции у Юпитера шестеро специалистов улавливают сигнал собственного маяка, пришедший раньше отправки.',
      seasons: [
        { number: 1, episodes: [
          episode(1, 'Нулевая орбита', 42, 'Новая смена принимает станцию незадолго до потери связи.'),
          episode(2, 'Позывной', 47, 'Команда восстанавливает запись с аварийного маяка.'),
          episode(3, 'Задержка сигнала', 44, 'Расследование приводит инженеров к отсеку старого радиомодуля.')
        ] },
        { number: 2, episodes: [
          episode(1, 'Точка сближения', 46, 'На радаре появляется незапланированный транспорт.'),
          episode(2, 'Обратное эхо', 49, 'Зазор между сигналом и событием начинает сокращаться.'),
          episode(3, 'Звёздный шум', 52, 'Инженеры готовят сеанс связи, от которого зависит возвращение.')
        ] }
      ]
    },
    {
      id: 'kordon', title: 'Зимний кордон', genre: 'Детектив', year: 2025, tone: 'green',
      poster: 'assets/poster-forest.jpg', still: 'assets/still-forest.jpg',
      description: 'Лесной инспектор замечает, что на заброшенном кордоне каждую ночь загорается свет. За несколько дней до метели она решает проверить дом.',
      seasons: [
        { number: 1, episodes: [
          episode(1, 'Окно в лесу', 40, 'На линии обхода появляется незнакомый свет.'),
          episode(2, 'Следы на насте', 43, 'Свежий снег показывает путь в закрытый участок леса.'),
          episode(3, 'Дежурный журнал', 42, 'Записи последней смены приводят к старой переправе.')
        ] }
      ]
    },
    {
      id: 'july', title: 'Улицы июля', genre: 'Драма', year: 2024, tone: 'rose',
      poster: 'assets/poster-july.jpg', still: 'assets/still-july.jpg',
      description: 'Летом уличная фотографка возвращается в родной район. Еженедельные прогулки складываются в портрет людей, которых она знала в детстве.',
      seasons: [
        { number: 1, episodes: [
          episode(1, 'Первый кадр', 31, 'На рынке незнакомец узнаёт себя на старом снимке.'),
          episode(2, 'Пустой двор', 33, 'Соседи готовят последний общий ужин перед переездом.')
        ] }
      ]
    },
    {
      id: 'lane', title: 'Переулки без обратного адреса', genre: 'Драма', year: 2023, tone: 'gold',
      description: 'Четыре истории из домов, в которых жильцы никогда не встречали своих соседей.',
      seasons: [
        { number: 1, episodes: [
          episode(1, 'Ключ у консьержа', 38, 'Сломанный замок знакомит двух жильцов одной лестничной площадки.'),
          episode(2, 'Почтовый ящик', 36, 'Курьер оставляет пустой пакет и записку с адресом.')
        ] }
      ]
    }
  ];

  var catalogs = { channels: channels, movies: movies, series: series };

  function item(kind, id) {
    return (catalogs[kind] || []).filter(function (entry) { return entry.id === id; })[0];
  }

  function day(offset, time) {
    var date = new Date(time === undefined ? Date.now() : time);
    var year = date.getFullYear();
    var month = date.getMonth();
    var number = date.getDate() + offset;
    return {
      start: +new Date(year, month, number),
      end: +new Date(year, month, number + 1)
    };
  }

  function schedule(channel, from, to) {
    if (!channel || !channel.programmes.length) return [];

    var pattern = channel.programmes;
    var cycle = pattern.reduce(function (length, entry) { return length + entry.minutes * minute; }, 0);
    var anchor = launch - (11 + (channel.number - 1) * 3) * minute;
    var cursor = anchor + Math.floor((from - anchor) / cycle) * cycle;
    var result = [];

    while (cursor < to) {
      pattern.forEach(function (entry) {
        var end = cursor + entry.minutes * minute;
        if (end > from && cursor < to) {
          result.push({
            id: channel.id + '_' + cursor,
            channelId: channel.id,
            title: entry.title,
            description: entry.description,
            start: cursor,
            end: end
          });
        }
        cursor = end;
      });
    }
    return result;
  }

  function onAir(channel, time) {
    var entries = schedule(channel, time, time + 120 * minute);
    return {
      current: entries[0] || null,
      next: entries[1] || null
    };
  }

  function programme(id) {
    var separator = id.lastIndexOf('_');
    var start = Number(id.slice(separator + 1));
    var channel = item('channels', id.slice(0, separator));
    var found = schedule(channel, start, start + 1)[0];
    return found && found.id === id ? found : null;
  }

  root.FervoData = {
    catalogs: catalogs,
    home: {
      feature: 'pesok',
      picks: [
        { kind: 'series', id: 'io' }, { kind: 'movies', id: 'neon' },
        { kind: 'series', id: 'kordon' }, { kind: 'movies', id: 'bereg' }
      ]
    },
    item: item,
    day: day,
    schedule: schedule,
    onAir: onAir,
    programme: programme,
    minute: minute
  };
}(window));
