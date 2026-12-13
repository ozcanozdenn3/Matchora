import { createHash } from 'node:crypto';
import { SPORTS } from '../src/sports.mjs';
import { canonicalTurkishCity } from '../src/turkish-locale.mjs';
import { PostgresStore } from '../src/store.mjs';

const SYSTEM_HOST_SUBJECT = 'system:matchora-community-host';
const TURKEY_OFFSET_MS = 3 * 3600000;

function deterministicUuid(seed) {
  const h = createHash('sha256').update(seed).digest('hex');
  return `${h.slice(0, 8)}-${h.slice(8, 12)}-5${h.slice(13, 16)}-${(8 + (parseInt(h[16], 16) % 4)).toString(16)}${h.slice(17, 20)}-${h.slice(20, 32)}`;
}

// All 81 provinces with canonical names matching backend/src/turkish-locale.mjs,
// valid districts matching TurkishLocale.kt, realistic coordinates, and local venue prefixes.
const PROVINCES = [
  { city: 'Adana', lat: 37.0000, lon: 35.3213, districts: ['Çukurova', 'Seyhan', 'Sarıçam', 'Yüreğir', 'Ceyhan'], count: 5 },
  { city: 'Adıyaman', lat: 37.7648, lon: 38.2786, districts: ['Merkez', 'Kahta', 'Besni'], count: 3 },
  { city: 'Afyonkarahisar', lat: 38.7507, lon: 30.5567, districts: ['Afyonkarahisar', 'Sandıklı', 'Bolvadin'], count: 3 },
  { city: 'Ağrı', lat: 39.7191, lon: 43.0503, districts: ['Merkez', 'Doğubayazıt', 'Patnos'], count: 3 },
  { city: 'Amasya', lat: 40.6499, lon: 35.8353, districts: ['Amasya', 'Merzifon', 'Suluova'], count: 3 },
  { city: 'Ankara', lat: 39.9208, lon: 32.8541, districts: ['Çankaya', 'Yenimahalle', 'Etimesgut', 'Gölbaşı', 'Keçiören', 'Altındağ', 'Mamak', 'Sincan'], count: 8 },
  { city: 'Antalya', lat: 36.8969, lon: 30.7133, districts: ['Muratpaşa', 'Konyaaltı', 'Alanya', 'Kaş', 'Manavgat'], count: 5 },
  { city: 'Artvin', lat: 41.1828, lon: 41.8183, districts: ['Artvin', 'Hopa', 'Borçka'], count: 3 },
  { city: 'Aydın', lat: 37.8560, lon: 27.8416, districts: ['Efeler', 'Kuşadası', 'Didim'], count: 3 },
  { city: 'Balıkesir', lat: 39.6484, lon: 27.8826, districts: ['Altıeylül', 'Karesi', 'Edremit', 'Ayvalık', 'Bandırma'], count: 3 },
  { city: 'Bilecik', lat: 40.1451, lon: 29.9799, districts: ['Bilecik', 'Bozüyük', 'Söğüt'], count: 3 },
  { city: 'Bingöl', lat: 38.8855, lon: 40.4966, districts: ['Bingöl', 'Genç', 'Solhan'], count: 3 },
  { city: 'Bitlis', lat: 38.4006, lon: 42.1095, districts: ['Bitlis', 'Tatvan', 'Ahlat'], count: 3 },
  { city: 'Bolu', lat: 40.7350, lon: 31.6061, districts: ['Bolu', 'Gerede', 'Mudurnu'], count: 3 },
  { city: 'Burdur', lat: 37.7203, lon: 30.2908, districts: ['Burdur', 'Bucak', 'Yeşilova'], count: 3 },
  { city: 'Bursa', lat: 40.1885, lon: 29.0610, districts: ['Nilüfer', 'Osmangazi', 'Yıldırım', 'Mudanya', 'İnegöl'], count: 5 },
  { city: 'Çanakkale', lat: 40.1553, lon: 26.4142, districts: ['Merkez', 'Gelibolu', 'Bozcaada', 'Biga'], count: 3 },
  { city: 'Çankırı', lat: 40.6013, lon: 33.6134, districts: ['Çankırı', 'Ilgaz', 'Çerkeş'], count: 3 },
  { city: 'Çorum', lat: 40.5506, lon: 34.9556, districts: ['Çorum', 'Sungurlu', 'Osmancık'], count: 3 },
  { city: 'Denizli', lat: 37.7765, lon: 29.0864, districts: ['Pamukkale', 'Merkezefendi', 'Honaz'], count: 3 },
  { city: 'Diyarbakır', lat: 37.9144, lon: 40.2306, districts: ['Kayapınar', 'Bağlar', 'Sur', 'Ergani', 'Bismil'], count: 5 },
  { city: 'Edirne', lat: 41.6771, lon: 26.5557, districts: ['Edirne', 'Keşan', 'Uzunköprü'], count: 3 },
  { city: 'Elazığ', lat: 38.6810, lon: 39.2264, districts: ['Elazığ', 'Kovancılar', 'Baskil'], count: 3 },
  { city: 'Erzincan', lat: 39.7500, lon: 39.5000, districts: ['Merkez'], count: 3 },
  { city: 'Erzurum', lat: 39.9043, lon: 41.2679, districts: ['Palandöken', 'Yakutiye', 'Aziziye'], count: 3 },
  { city: 'Eskişehir', lat: 39.7767, lon: 30.5206, districts: ['Odunpazarı', 'Tepebaşı', 'Sivrihisar', 'Çifteler', 'Alpu'], count: 5 },
  { city: 'Gaziantep', lat: 37.0662, lon: 37.3833, districts: ['Şehitkamil', 'Şahinbey', 'Nizip', 'İslahiye', 'Nurdağı'], count: 5 },
  { city: 'Giresun', lat: 40.9128, lon: 38.3895, districts: ['Giresun', 'Bulancak', 'Görele'], count: 3 },
  { city: 'Gümüşhane', lat: 40.4603, lon: 39.4814, districts: ['Gümüşhane', 'Kelkit', 'Torul'], count: 3 },
  { city: 'Hakkâri', lat: 37.5744, lon: 43.7408, districts: ['Hakkâri', 'Yüksekova', 'Şemdinli'], count: 3 },
  { city: 'Hatay', lat: 36.2023, lon: 36.1613, districts: ['Antakya', 'Defne', 'İskenderun', 'Arsuz'], count: 3 },
  { city: 'Isparta', lat: 37.7648, lon: 30.5566, districts: ['Isparta', 'Eğirdir', 'Yalvaç'], count: 3 },
  { city: 'Mersin', lat: 36.8121, lon: 34.6415, districts: ['Mezitli', 'Yenişehir', 'Toroslar', 'Akdeniz', 'Silifke'], count: 5 },
  { city: 'İstanbul', lat: 41.0082, lon: 28.9784, districts: ['Kadıköy', 'Beşiktaş', 'Ataşehir', 'Bakırköy', 'Sarıyer', 'Üsküdar', 'Maltepe', 'Zeytinburnu'], count: 8 },
  { city: 'İzmir', lat: 38.4237, lon: 27.1428, districts: ['Karşıyaka', 'Bornova', 'Konak', 'Urla', 'Çeşme', 'Balçova', 'Buca', 'Gaziemir'], count: 8 },
  { city: 'Kars', lat: 40.6013, lon: 43.0975, districts: ['Kars', 'Sarıkamış', 'Kağızman'], count: 3 },
  { city: 'Kastamonu', lat: 41.3887, lon: 33.7827, districts: ['Kastamonu', 'Tosya', 'Taşköprü'], count: 3 },
  { city: 'Kayseri', lat: 38.7312, lon: 35.4787, districts: ['Melikgazi', 'Talas', 'Kocasinan', 'Develi', 'İncesu'], count: 5 },
  { city: 'Kırklareli', lat: 41.7333, lon: 27.2167, districts: ['Merkez', 'Lüleburgaz', 'Babaeski'], count: 3 },
  { city: 'Kırşehir', lat: 39.1425, lon: 34.1709, districts: ['Kırşehir', 'Kaman', 'Mucur'], count: 3 },
  { city: 'Kocaeli', lat: 40.7654, lon: 29.9408, districts: ['İzmit', 'Kartepe', 'Gebze', 'Başiskele', 'Gölcük'], count: 5 },
  { city: 'Konya', lat: 37.8746, lon: 32.4932, districts: ['Selçuklu', 'Meram', 'Karatay', 'Ereğli', 'Akşehir'], count: 5 },
  { city: 'Kütahya', lat: 39.4167, lon: 29.9833, districts: ['Kütahya', 'Tavşanlı', 'Simav'], count: 3 },
  { city: 'Malatya', lat: 38.3552, lon: 38.3095, districts: ['Yeşilyurt', 'Battalgazi', 'Darende'], count: 3 },
  { city: 'Manisa', lat: 38.6191, lon: 27.4289, districts: ['Yunusemre', 'Şehzadeler', 'Salihli'], count: 3 },
  { city: 'Kahramanmaraş', lat: 37.5858, lon: 36.9371, districts: ['Onikişubat', 'Dulkadiroğlu', 'Elbistan'], count: 3 },
  { city: 'Mardin', lat: 37.3212, lon: 40.7245, districts: ['Artuklu', 'Kızıltepe', 'Midyat'], count: 3 },
  { city: 'Muğla', lat: 37.2153, lon: 28.3636, districts: ['Bodrum', 'Fethiye', 'Marmaris', 'Datça', 'Menteşe'], count: 5 },
  { city: 'Muş', lat: 38.7432, lon: 41.5064, districts: ['Muş', 'Bulanık', 'Malazgirt'], count: 3 },
  { city: 'Nevşehir', lat: 38.6244, lon: 34.7239, districts: ['Nevşehir', 'Ürgüp', 'Avanos'], count: 3 },
  { city: 'Niğde', lat: 37.9667, lon: 34.6833, districts: ['Niğde', 'Bor', 'Ulukışla'], count: 3 },
  { city: 'Ordu', lat: 40.9839, lon: 37.8764, districts: ['Altınordu', 'Ünye', 'Fatsa'], count: 3 },
  { city: 'Rize', lat: 41.0201, lon: 40.5234, districts: ['Rize', 'Ardeşen', 'Çayeli'], count: 3 },
  { city: 'Sakarya', lat: 40.7569, lon: 30.3781, districts: ['Serdivan', 'Adapazarı', 'Sapanca'], count: 3 },
  { city: 'Samsun', lat: 41.2867, lon: 36.3300, districts: ['Atakum', 'İlkadım', 'Canik', 'Bafra', 'Çarşamba'], count: 5 },
  { city: 'Siirt', lat: 37.9333, lon: 41.9500, districts: ['Siirt', 'Kurtalan', 'Tillo'], count: 3 },
  { city: 'Sinop', lat: 42.0231, lon: 35.1531, districts: ['Sinop', 'Gerze', 'Boyabat'], count: 3 },
  { city: 'Sivas', lat: 39.7477, lon: 37.0179, districts: ['Sivas', 'Şarkışla', 'Divriği'], count: 3 },
  { city: 'Tekirdağ', lat: 40.9833, lon: 27.5167, districts: ['Süleymanpaşa', 'Çorlu', 'Çerkezköy'], count: 3 },
  { city: 'Tokat', lat: 40.3167, lon: 36.5500, districts: ['Tokat', 'Erbaa', 'Turhal'], count: 3 },
  { city: 'Trabzon', lat: 41.0027, lon: 39.7168, districts: ['Ortahisar', 'Akçaabat', 'Yomra', 'Araklı', 'Of'], count: 5 },
  { city: 'Tunceli', lat: 39.1079, lon: 39.5401, districts: ['Tunceli', 'Pertek', 'Ovacık'], count: 3 },
  { city: 'Şanlıurfa', lat: 37.1674, lon: 38.7955, districts: ['Haliliye', 'Karaköprü', 'Eyyübiye'], count: 3 },
  { city: 'Uşak', lat: 38.6823, lon: 29.4082, districts: ['Uşak', 'Banaz', 'Eşme'], count: 3 },
  { city: 'Van', lat: 38.4942, lon: 43.3800, districts: ['İpekyolu', 'Tuşba', 'Edremit'], count: 3 },
  { city: 'Yozgat', lat: 39.8181, lon: 34.8147, districts: ['Yozgat', 'Sorgun', 'Yerköy'], count: 3 },
  { city: 'Zonguldak', lat: 41.4564, lon: 31.7987, districts: ['Merkez', 'Ereğli', 'Kozlu'], count: 3 },
  { city: 'Aksaray', lat: 38.3687, lon: 34.0370, districts: ['Aksaray', 'Ortaköy', 'Güzelyurt'], count: 3 },
  { city: 'Bayburt', lat: 40.2552, lon: 40.2249, districts: ['Merkez'], count: 3 },
  { city: 'Karaman', lat: 37.1759, lon: 33.2287, districts: ['Karaman', 'Ermenek'], count: 3 },
  { city: 'Kırıkkale', lat: 39.8468, lon: 33.5153, districts: ['Kırıkkale', 'Yahşihan'], count: 3 },
  { city: 'Batman', lat: 37.8812, lon: 41.1351, districts: ['Batman', 'Kozluk', 'Hasankeyf'], count: 3 },
  { city: 'Şırnak', lat: 37.5164, lon: 42.4611, districts: ['Şırnak', 'Cizre', 'Silopi'], count: 3 },
  { city: 'Bartın', lat: 41.6344, lon: 32.3375, districts: ['Bartın', 'Amasra', 'Ulus'], count: 3 },
  { city: 'Ardahan', lat: 41.1105, lon: 42.7022, districts: ['Ardahan', 'Göle', 'Çıldır'], count: 3 },
  { city: 'Iğdır', lat: 39.9167, lon: 44.0333, districts: ['Iğdır', 'Tuzluca', 'Aralık'], count: 3 },
  { city: 'Yalova', lat: 40.6500, lon: 29.2667, districts: ['Yalova', 'Çınarcık', 'Termal'], count: 3 },
  { city: 'Karabük', lat: 41.2061, lon: 32.6204, districts: ['Merkez', 'Safranbolu', 'Yenice'], count: 3 },
  { city: 'Kilis', lat: 36.7184, lon: 37.1212, districts: ['Kilis', 'Musabeyli'], count: 3 },
  { city: 'Osmaniye', lat: 37.0742, lon: 36.2478, districts: ['Osmaniye', 'Kadirli', 'Düziçi'], count: 3 },
  { city: 'Düzce', lat: 40.8438, lon: 31.1565, districts: ['Düzce', 'Akçakoca', 'Gölyaka'], count: 3 },
];

// Metadata templates for all 63 SPORTS in backend/src/sports.mjs
const SPORT_SPECS = {
  FOOTBALL: { label: 'Halı Saha Futbolu', venueSuffix: 'Spor Kompleksi', capacity: 14, duration: 60, price: 220, format: '7v7', desc: 'Her seviyeye açık akşam halı saha buluşması. Eksik oyuncular bekleniyor, formalar sahada dağıtılacak.' },
  TENNIS: { label: 'Tenis Maçı', venueSuffix: 'Tenis Kulübü', capacity: 4, duration: 90, price: 300, format: 'Tekler / Çiftler', desc: 'Keyifli ve tempolu kort buluşması. Orta ve başlangıç-orta seviye oyuncular katılabilir.' },
  PADEL: { label: 'Padel Buluşması', venueSuffix: 'Padel Kortları', capacity: 4, duration: 90, price: 350, format: '2v2 Çiftler', desc: 'Dört kişilik sosyal padel maçı. Raket kiralama tesiste mevcuttur.' },
  BASKETBALL: { label: 'Basketbol Maçı', venueSuffix: 'Kapalı Spor Salonu', capacity: 10, duration: 75, price: 150, format: '5v5 Tam Saha', desc: 'Tam saha 5v5 basketbol maçı. Fair-play odaklı sosyal karşılaşma.' },
  VOLLEYBALL: { label: 'Voleybol Buluşması', venueSuffix: 'Gençlik Spor Salonu', capacity: 12, duration: 90, price: 140, format: '6v6 Salon', desc: 'Karma 6v6 salon voleybolu. Temel pas ve servis bilen tüm sporculara açık.' },
  RUNNING: { label: 'Şehir Koşusu', venueSuffix: 'Millet Bahçesi Koşu Parkuru', capacity: 20, duration: 60, price: 0, format: '5-8 km Grup Koşusu', desc: 'Sabah veya akşam temposunda sosyal grup koşusu. Yeni başlayanlara da uygun 6:00-6:30 pace.' },
  SWIMMING: { label: 'Yüzme Antrenmanı', venueSuffix: 'Olimpik Yüzme Havuzu', capacity: 10, duration: 60, price: 180, format: 'Kulvar Grup', desc: 'Yarı olimpik havuzda serbest ve teknik yüzme buluşması. Bone ve gözlük getirmeniz yeterli.' },
  TABLE_TENNIS: { label: 'Masa Tenisi Turnuvası', venueSuffix: 'Masa Tenisi Salonu', capacity: 8, duration: 90, price: 100, format: 'Tekler / Dönerli', desc: 'Dönerli set formatında masa tenisi akşamı. Raket ve top tesiste sağlanır.' },
  BADMINTON: { label: 'Badminton Buluşması', venueSuffix: 'Çok Amaçlı Spor Salonu', capacity: 6, duration: 75, price: 120, format: 'Çiftler / Tekler', desc: 'Kapalı salonda tüytop badminton seansı. Raket paylaşımı yapılabilir.' },
  FITNESS: { label: 'Fonksiyonel Fitness', venueSuffix: 'Atletik Fitness Merkezi', capacity: 12, duration: 60, price: 150, format: 'Grup Antrenmanı', desc: 'İstasyon çalışması ve kuvvet antrenmanı buluşması. Her seviyeye göre ağırlık uyarlanır.' },
  PILATES_YOGA: { label: 'Pilates & Yoga Seansı', venueSuffix: 'Stüdyo & Park Alanı', capacity: 14, duration: 60, price: 160, format: 'Mat Grup Dersi', desc: 'Esneme, core güçlendirme ve nefes çalışması. Matınızı getirmeniz önerilir.' },
  CYCLING: { label: 'Bisiklet Sürüşü', venueSuffix: 'Sahil & Bulvar Buluşma Noktası', capacity: 18, duration: 120, price: 0, format: '25 km Grup Sürüşü', desc: 'Kask zorunlu, 22-25 km/s ortalama tempolu sosyal grup sürüşü.' },
  HANDBALL: { label: 'Hentbol Antrenman Maçı', venueSuffix: 'Kapalı Spor Salonu', capacity: 14, duration: 75, price: 110, format: '7v7 Salon', desc: 'Hentbol severler için karma hazırlık maçı. Her seviyeye açık.' },
  FUTSAL: { label: 'Futsal Maçı', venueSuffix: 'Parke Salon', capacity: 10, duration: 60, price: 180, format: '5v5 Parke', desc: 'Hızlı tempolu salon futsal karşılaşması. Tabanı iz bırakmayan salon ayakkabısı gerekir.' },
  RUGBY: { label: 'Touch Ragbi Buluşması', venueSuffix: 'Çim Spor Sahası', capacity: 14, duration: 75, price: 90, format: '7v7 Touch Ragbi', desc: 'Temassız touch ragbi tanıtım ve sosyal maçı. Yeni denemek isteyenlere de açık.' },
  AMERICAN_FOOTBALL: { label: 'Flag Futbol Maçı', venueSuffix: 'Atletizm & Çim Sahası', capacity: 12, duration: 90, price: 100, format: '5v5 Flag Futbol', desc: 'Ekipmansız ve güvenli bayrak futbolu buluşması. Kurallar başlangıçta kısaca anlatılır.' },
  BASEBALL: { label: 'Beyzbol Antrenmanı', venueSuffix: 'Açık Spor Kompleksi', capacity: 14, duration: 90, price: 100, format: 'Atış & Vuruş Çalışması', desc: 'Temel yakalama, atış ve vuruş pratiği yapılan açık hava beyzbol buluşması.' },
  SOFTBALL: { label: 'Softbol Maçı', venueSuffix: 'Şehir Spor Sahası', capacity: 14, duration: 90, price: 90, format: 'Sosyal Karma Maç', desc: 'Yeni başlayanlar için keyifli karma softbol buluşması. Eldiven ve sopa paylaşılır.' },
  CRICKET: { label: 'Kriket Sosyal Maçı', venueSuffix: 'Çok Amaçlı Çim Saha', capacity: 12, duration: 120, price: 80, format: '6v6 Tenis Topu Kriket', desc: 'Kısa format sosyal kriket karşılaşması. Tüm spor severlere açık.' },
  HOCKEY: { label: 'Çim Hokeyi Buluşması', venueSuffix: 'Spor Kompleksi Çim Saha', capacity: 12, duration: 75, price: 110, format: '6v6 Mini Saha', desc: 'Dar alanda hızlı pas oyunu odaklı sosyal çim hokeyi antrenmanı.' },
  ICE_HOCKEY: { label: 'Buz Hokeyi Seansı', venueSuffix: 'Buz Sporları Salonu', capacity: 12, duration: 75, price: 320, format: '5v5 Buz Pisti', desc: 'Olimpik buz pistinde hokey maçı ve pas drilleri. Temel paten hakimiyeti önerilir.' },
  WATER_POLO: { label: 'Su Topu Maçı', venueSuffix: 'Kapalı Yüzme Havuzu', capacity: 12, duration: 60, price: 170, format: '6v6 Havuz', desc: 'Yüzme bilen katılımcılar için eğlenceli su topu karşılaşması.' },
  BEACH_VOLLEYBALL: { label: 'Plaj Voleybolu', venueSuffix: 'Sahil Kum Sahası', capacity: 8, duration: 90, price: 120, format: '2v2 / 4v4 Kum', desc: 'Sahil kum kortunda dönüşümlü plaj voleybolu setleri.' },
  SQUASH: { label: 'Squash Buluşması', venueSuffix: 'Squash Kulübü', capacity: 4, duration: 60, price: 280, format: '1v1 / Dönerli', desc: 'Yüksek tempolu kapalı kort squash maçı. Salon ayakkabısı zorunludur.' },
  PICKLEBALL: { label: 'Pickleball Maçı', venueSuffix: 'Raket Sporları Merkezi', capacity: 4, duration: 90, price: 200, format: 'Çiftler Sosyal', desc: 'Öğrenmesi çok kolay pickleball çiftler buluşması. Raket ve top mevcuttur.' },
  BOXING: { label: 'Boks Teknik & Lap Çalışması', venueSuffix: 'Dövüş Sporları Salonu', capacity: 10, duration: 75, price: 180, format: 'Lap & Gölge Boksu', desc: 'Temel gard, ayak oyunu ve kum torbası kondisyon seansı. Bandaj getirmeniz önerilir.' },
  KICKBOXING: { label: 'Kick Boks Kondisyon Seansı', venueSuffix: 'Mücadele Sporları Salonu', capacity: 10, duration: 75, price: 180, format: 'Torba & Teknik', desc: 'Yüksek tempolu tekme-yumruk kombinasyonları ve kardiyo antrenmanı.' },
  WRESTLING: { label: 'Güreş Teknik Antrenmanı', venueSuffix: 'Güreş Eğitim Merkezi', capacity: 10, duration: 75, price: 100, format: 'Minder & Kondisyon', desc: 'Minder ısınması, temel tutuş ve denge drilleri içeren güreş buluşması.' },
  JUDO: { label: 'Judo Tatami Buluşması', venueSuffix: 'Uzak Doğu Spor Salonu', capacity: 10, duration: 75, price: 130, format: 'Teknik & Ukemi', desc: 'Düşüş teknikleri, kavrama ve temel atış tekrarları için tatami seansı.' },
  KARATE: { label: 'Karate Kata & Kihon Seansı', venueSuffix: 'Dojo Spor Merkezi', capacity: 10, duration: 75, price: 130, format: 'Kihon & Kata', desc: 'Her kuşaktan katılımcıya açık temel teknik ve kata çalışma buluşması.' },
  TAEKWONDO: { label: 'Tekvando Teknik Antrenmanı', venueSuffix: 'Spor Salonu Tatami Alanı', capacity: 10, duration: 75, price: 130, format: 'Tekme & Esneklik', desc: 'Raket/ellilik hedeflere tekme kombinasyonları ve esneme antrenmanı.' },
  FENCING: { label: 'Eskrim Tanıtım & Maç', venueSuffix: 'Eskrim Pisti Salonu', capacity: 8, duration: 90, price: 240, format: 'Flöre / Epe Pratik', desc: 'Ayak oyunu ve hedef çalışması içeren eskrim buluşması.' },
  ATHLETICS: { label: 'Atletizm Pist Çalışması', venueSuffix: 'Tartan Atletizm Pisti', capacity: 16, duration: 75, price: 0, format: 'İnterval & Driller', desc: 'Tartan pistte koşu drilleri, kısa sprintler ve esneme antrenmanı.' },
  GYMNASTICS: { label: 'Jimnastik & Mobilite', venueSuffix: 'Jimnastik Salonu', capacity: 10, duration: 75, price: 180, format: 'Esneklik & Denge', desc: 'Vücut ağırlığıyla core kuvveti, amut ve esneklik çalışması.' },
  WEIGHTLIFTING: { label: 'Halter & Kuvvet Seansı', venueSuffix: 'Performans Salonu', capacity: 8, duration: 75, price: 190, format: 'Teknik & Barbell', desc: 'Squat, deadlift ve olimpik kaldırış teknikleri odaklı küçük grup antrenmanı.' },
  CROSSFIT: { label: 'CrossFit WOD Buluşması', venueSuffix: 'CrossFit Box', capacity: 12, duration: 60, price: 220, format: 'Takım WOD', desc: 'Eşli ve grup WOD antrenmanı. Hareketler seviyeye göre ölçeklenir.' },
  DANCE: { label: 'Sosyal Dans & Ritim', venueSuffix: 'Dans & Hareket Stüdyosu', capacity: 16, duration: 75, price: 170, format: 'Grup Koreografi', desc: 'Enerjik müzik eşliğinde herkesin katılabileceği başlangıç seviye dans seansı.' },
  HIKING: { label: 'Doğa Yürüyüşü Rotası', venueSuffix: 'Tabiat Parkı Girişi', capacity: 20, duration: 180, price: 0, format: '10 km Doğa Parkuru', desc: 'Orta kolaylıkta doğa yürüyüşü. Su, atıştırmalık ve yürüyüş ayakkabısı önerilir.' },
  CLIMBING: { label: 'Tırmanış (Boulder) Seansı', venueSuffix: 'Tırmanış Duvarı Merkezi', capacity: 10, duration: 120, price: 250, format: 'Boulder & Rotalar', desc: 'İç mekan boulder duvarlarında rota çözme ve ısınma buluşması.' },
  ORIENTEERING: { label: 'Şehir & Orman Oryantiringi', venueSuffix: 'Kent Ormanı Girişi', capacity: 16, duration: 90, price: 0, format: 'Harita ile Hedef Bulma', desc: 'Pusula ve harita ile eğlenceli kontrol noktası bulma etkinliği. Başlangıç parkuru var.' },
  TRIATHLON: { label: 'Triatlon Geçiş Antrenmanı', venueSuffix: 'Sahil Parkuru & Havuz', capacity: 12, duration: 120, price: 100, format: 'Bisiklet + Koşu Brick', desc: 'Bisikletten koşuya geçiş (brick) antrenmanı ve teknik paylaşımı.' },
  ROWING: { label: 'Kürek Buluşması', venueSuffix: 'Su Sporları Merkezi', capacity: 8, duration: 90, price: 260, format: 'Takım Teknesi', desc: 'Sakin suda koordinasyon ve ritim odaklı grup kürek antrenmanı.' },
  CANOEING: { label: 'Kano Turu & Teknik', venueSuffix: 'Su Sporları İskelesi', capacity: 10, duration: 90, price: 240, format: 'Grup Kano Parkuru', desc: 'Can yeleği ve ekipman dahil başlangıç-orta seviye kano buluşması.' },
  SAILING: { label: 'Yelken Seyri Buluşması', venueSuffix: 'Yelken Kulübü Marina', capacity: 8, duration: 150, price: 350, format: 'Ekip Seyri', desc: 'Rüzgar okuması, trim ve temel manevralarla güvenli körfez/deniz yelken seyri.' },
  SURFING: { label: 'Sörf & Deniz Seansı', venueSuffix: 'Plaj Sörf Merkezi', capacity: 10, duration: 120, price: 320, format: 'Dalga / SUP', desc: 'Denge tahtası, sörf veya SUP ile deniz buluşması. Neopren ve tahta kiralanabilir.' },
  DIVING: { label: 'Dalış & Şnorkel Buluşması', venueSuffix: 'Dalış Merkezi İskelesi', capacity: 8, duration: 150, price: 400, format: 'Kıyı Dalışı', desc: 'Bröveli dalıcılar ve şnorkelle keşif yapmak isteyenler için güvenli kıyı dalışı.' },
  SKIING: { label: 'Kayak Grup Kayışı', venueSuffix: 'Kayak Merkezi Ana Pist', capacity: 12, duration: 180, price: 0, format: 'Pist Grup Kayışı', desc: 'Pistlerde ortak tempo ile kayak buluşması. Herkes kendi skipassını alır.' },
  SNOWBOARDING: { label: 'Snowboard Buluşması', venueSuffix: 'Kış Sporları Pist Alanı', capacity: 10, duration: 180, price: 0, format: 'All-Mountain Pist', desc: 'Pist ve carving odaklı keyifli snowboard grup sürüşü.' },
  ICE_SKATING: { label: 'Buz Pateni Halk Seansı', venueSuffix: 'Buz Pisti Salonu', capacity: 14, duration: 60, price: 220, format: 'Serbest Paten', desc: 'Müzik eşliğinde sosyal buz pateni buluşması. Paten kiralama gişeden yapılır.' },
  SKATEBOARDING: { label: 'Kaykay Skatepark Buluşması', venueSuffix: 'Gençlik Skatepark Alanı', capacity: 12, duration: 90, price: 0, format: 'Serbest Sürüş & Game of SKATE', desc: 'Başlangıç ve orta seviye kaykaycılar için rampa ve düz zemin pratik buluşması.' },
  ROLLER_SKATING: { label: 'Paten Sahil & Pist Sürüşü', venueSuffix: 'Paten Pisti & Park Yolu', capacity: 14, duration: 90, price: 0, format: 'Grup Sürüşü', desc: 'Düz ve güvenli parkurda sosyal paten sürüşü. Kask ve bileklik önerilir.' },
  GOLF: { label: 'Golf Driving Range', venueSuffix: 'Golf Kulübü Sahası', capacity: 6, duration: 90, price: 350, format: 'Range & Putting', desc: 'Vuruş alanı ve kısa oyun çalışması. Sopa kiralama tesisten yapılabilir.' },
  ARCHERY: { label: 'Okçuluk Atış Seansı', venueSuffix: 'Okçuluk Tesisleri', capacity: 10, duration: 75, price: 190, format: 'Hedef Okçuluğu', desc: 'Güvenlik brifingi sonrası klasik veya geleneksel yay ile hedef atış buluşması.' },
  EQUESTRIAN: { label: 'Binicilik & Manej Seansı', venueSuffix: 'Atlı Spor Kulübü', capacity: 6, duration: 60, price: 400, format: 'Manej Sürüşü', desc: 'Biniş ekipmanları tesiste sağlanan grup manej binicilik buluşması.' },
  BOWLING: { label: 'Bowling Akşamı', venueSuffix: 'Bowling Salonu', capacity: 8, duration: 90, price: 240, format: '2 Oyun Sosyal Lig', desc: 'İki hat üzerinde eğlenceli sosyal bowling buluşması. Ayakkabı dahildir.' },
  BILLIARDS: { label: 'Bilardo Buluşması', venueSuffix: 'Bilardo Akademisi', capacity: 6, duration: 90, price: 180, format: '3 Bant / Amerikan', desc: 'Hem 3 bant hem Amerikan masalarında keyifli eşleşmeli bilardo akşamı.' },
  DARTS: { label: 'Dart Turnuva Akşamı', venueSuffix: 'Dart & Sosyal Kulüp', capacity: 8, duration: 90, price: 100, format: '501 Dönerli', desc: '501 puan formatında samimi dart buluşması. Başlangıç oyuncularına açık.' },
  ESPORTS_FC: { label: 'FC 25 Turnuva Lobisi', venueSuffix: 'Online · Crossplay Lobi', capacity: 4, duration: 60, price: 0, format: '1v1 / Co-op Dostluk', desc: 'PS5/PC crossplay açık akşam FC 25 maçları. Bağlantı ve lobi kodu sohbette paylaşılır.', gamePlatform: 'PS5 / Crossplay', gameServer: 'TR / Avrupa', voiceChannel: 'Matchora Sohbet', hostGameTag: 'MatchoraFC' },
  ESPORTS_VALORANT: { label: 'Valorant 5v5 Özel Lobi', venueSuffix: 'Online · İstanbul Sunucusu', capacity: 10, duration: 90, price: 0, format: '5v5 Derecesiz / Özel', desc: 'Toksiklikten uzak, iletişim odaklı 5v5 özel oyun gecesi. Her rütbe katılabilir.', gamePlatform: 'PC (Riot Client)', gameServer: 'TR · İstanbul', voiceChannel: 'Matchora Sesli Lobi', hostGameTag: 'Matchora#TR1' },
  ESPORTS_LOL: { label: 'League of Legends 5v5 Maç', venueSuffix: 'Online · TR Sunucusu', capacity: 10, duration: 90, price: 0, format: '5v5 Sihirdar Vadisi', desc: 'Dengeli takımlarla eğlenceli özel Sihirdar Vadisi karşılaşması.', gamePlatform: 'PC (LoL Client)', gameServer: 'TR Sunucusu', voiceChannel: 'Matchora Sesli Lobi', hostGameTag: 'MatchoraTR' },
  ESPORTS_CS2: { label: 'CS2 5v5 Akşam Lobisi', venueSuffix: 'Online · FACEIT / Özel Sunucu', capacity: 10, duration: 90, price: 0, format: '5v5 Rekabetçi Haritalar', desc: 'Düşük pingli özel sunucuda dostane 5v5 CS2 maçı.', gamePlatform: 'PC (Steam)', gameServer: 'TR / Viyana', voiceChannel: 'Matchora Sesli Lobi', hostGameTag: 'MatchoraCS2' },
  CHESS: { label: 'Satranç Hızlı Masa Buluşması', venueSuffix: 'Satranç Merkezi & Kafe', capacity: 10, duration: 90, price: 0, format: '10+5 Rapid İsviçre', desc: 'Saatli 10+5 hızlı satranç masaları. Taş ve saatler masalarda hazır.', gamePlatform: 'Yüz yüze / Masa', gameServer: 'Merkez Salon', voiceChannel: '', hostGameTag: '' },
  CUSTOM: { label: 'Özel Branş Buluşması', venueSuffix: 'Açık Spor Alanı', capacity: 12, duration: 75, price: 120, format: 'Grup Sosyal Maç', desc: 'Keyifli ve kapsayıcı açık spor buluşması. İlk kez deneyecek sporculara da uygun.' },
};

const CUSTOM_SPORT_NAMES = [
  'Ayak Tenisi',
  'Ultimate Frizbi',
  'Paintball & Airsoft',
  'Karting',
  'Masa Futbolu (Langırt)',
];

// Geographically appropriate curated placements for niche/weather/water sports so winter/sea sports match reality
const CURATED_PLACEMENTS = [
  // Winter & Ice
  { city: 'Erzurum', sport: 'SKIING', district: 'Palandöken', venue: 'Palandöken Kayak Merkezi Gondol Önü' },
  { city: 'Kayseri', sport: 'SKIING', district: 'Melikgazi', venue: 'Erciyes Tekir Kapı Kayak Pisti' },
  { city: 'Bursa', sport: 'SKIING', district: 'Osmangazi', venue: 'Uludağ 1. Gelişim Bölgesi Pisti' },
  { city: 'Kars', sport: 'SKIING', district: 'Sarıkamış', venue: 'Sarıkamış Cıbıltepe Kayak Merkezi' },
  { city: 'Bolu', sport: 'SNOWBOARDING', district: 'Bolu', venue: 'Kartalkaya Ana Pist Buluşma Alanı' },
  { city: 'Isparta', sport: 'SNOWBOARDING', district: 'Isparta', venue: 'Davraz Kayak Merkezi Telesiyej Yanı' },
  { city: 'Erzurum', sport: 'SNOWBOARDING', district: 'Palandöken', venue: 'Palandöken Ejder Pisti Girişi' },
  { city: 'Ankara', sport: 'ICE_HOCKEY', district: 'Çankaya', venue: 'Bahçelievler Olimpik Buz Pisti' },
  { city: 'İstanbul', sport: 'ICE_HOCKEY', district: 'Zeytinburnu', venue: 'Zeytinburnu Buz Adası Pisti' },
  { city: 'Kocaeli', sport: 'ICE_HOCKEY', district: 'İzmit', venue: 'Kocaeli Olimpik Buz Sporları Salonu' },
  { city: 'İzmir', sport: 'ICE_SKATING', district: 'Bornova', venue: 'Aşık Veysel Buz Sporları Salonu' },
  { city: 'Ankara', sport: 'ICE_SKATING', district: 'Yenimahalle', venue: 'Yenimahalle Buz Pateni Pisti' },
  { city: 'İstanbul', sport: 'ICE_SKATING', district: 'Ataşehir', venue: 'Ataşehir Buz Pisti Salonu' },

  // Sea / Water / Beach
  { city: 'İzmir', sport: 'SURFING', district: 'Çeşme', venue: 'Alaçatı Rüzgar Sörfü Koyu' },
  { city: 'Muğla', sport: 'SURFING', district: 'Datça', venue: 'Datça Sörf & SUP Plajı' },
  { city: 'İstanbul', sport: 'SURFING', district: 'Sarıyer', venue: 'Kilyos Sahil Sörf Noktası' },
  { city: 'Muğla', sport: 'SAILING', district: 'Bodrum', venue: 'Bodrum Milta Marina Yelken Kulübü' },
  { city: 'İzmir', sport: 'SAILING', district: 'Urla', venue: 'Urla İskele Yelken Kulübü' },
  { city: 'İstanbul', sport: 'SAILING', district: 'Kadıköy', venue: 'Kalamış Marina Yelken İskelesi' },
  { city: 'Antalya', sport: 'DIVING', district: 'Kaş', venue: 'Kaş Liman Dalış İskelesi' },
  { city: 'Muğla', sport: 'DIVING', district: 'Fethiye', venue: 'Fethiye Körfezi Dalış Merkezi' },
  { city: 'Çanakkale', sport: 'DIVING', district: 'Bozcaada', venue: 'Bozcaada Liman Dalış Noktası' },
  { city: 'Antalya', sport: 'BEACH_VOLLEYBALL', district: 'Konyaaltı', venue: 'Konyaaltı Sahili Kum Kortu' },
  { city: 'Samsun', sport: 'BEACH_VOLLEYBALL', district: 'Atakum', venue: 'Atakum Sahil Plaj Voleybolu Alanı' },
  { city: 'Sinop', sport: 'BEACH_VOLLEYBALL', district: 'Sinop', venue: 'Kumkapı Plaj Voleybolu Sahası' },
  { city: 'Muğla', sport: 'BEACH_VOLLEYBALL', district: 'Marmaris', venue: 'Marmaris Uzunyalı Kum Sahası' },
  { city: 'Sakarya', sport: 'ROWING', district: 'Sapanca', venue: 'Sapanca Gölü Kürek İskelesi' },
  { city: 'İstanbul', sport: 'ROWING', district: 'Sarıyer', venue: 'Boğaz & Haliç Kürek Kulübü' },
  { city: 'Adana', sport: 'ROWING', district: 'Çukurova', venue: 'Seyhan Baraj Gölü Su Sporları Merkezi' },
  { city: 'Eskişehir', sport: 'CANOEING', district: 'Tepebaşı', venue: 'Porsuk Çayı Kano İskelesi' },
  { city: 'Rize', sport: 'CANOEING', district: 'Ardeşen', venue: 'Fırtına Deresi Kano Parkuru' },
  { city: 'Artvin', sport: 'CANOEING', district: 'Borçka', venue: 'Çoruh Su Sporları Alanı' },
  { city: 'İzmir', sport: 'WATER_POLO', district: 'Karşıyaka', venue: 'Karşıyaka Olimpik Havuzu' },
  { city: 'Bursa', sport: 'WATER_POLO', district: 'Nilüfer', venue: 'Nilüfer Yüzme İhtisas Havuzu' },
  { city: 'Adana', sport: 'WATER_POLO', district: 'Seyhan', venue: 'Atatürk Yüzme Havuzu' },
  { city: 'Antalya', sport: 'TRIATHLON', district: 'Alanya', venue: 'Alanya İskele Triatlon Parkuru' },
  { city: 'Balıkesir', sport: 'TRIATHLON', district: 'Edremit', venue: 'Akçay Sahil Koşu & Bisiklet Hattı' },
  { city: 'İstanbul', sport: 'TRIATHLON', district: 'Bakırköy', venue: 'Florya Sahil Triatlon Buluşması' },

  // Golf / Equestrian / Climbing / Hiking
  { city: 'Antalya', sport: 'GOLF', district: 'Muratpaşa', venue: 'Antalya Golf Driving Range' },
  { city: 'İstanbul', sport: 'GOLF', district: 'Sarıyer', venue: 'Kemer Golf Practice Alanı' },
  { city: 'Muğla', sport: 'GOLF', district: 'Bodrum', venue: 'Bodrum Golf & Tenis Kulübü' },
  { city: 'Nevşehir', sport: 'EQUESTRIAN', district: 'Ürgüp', venue: 'Kapadokya Atlı Spor Manej Alanı' },
  { city: 'Bursa', sport: 'EQUESTRIAN', district: 'Nilüfer', venue: 'Bursa Atlı Spor Kulübü' },
  { city: 'Ankara', sport: 'EQUESTRIAN', district: 'Gölbaşı', venue: 'Gölbaşı Atlı Spor Tesisleri' },
  { city: 'Nevşehir', sport: 'HIKING', district: 'Avanos', venue: 'Kızılçukur Vadi Yürüyüş Başlangıcı' },
  { city: 'Trabzon', sport: 'HIKING', district: 'Ortahisar', venue: 'Boztepe & Sera Gölü Doğa Parkuru' },
  { city: 'Bolu', sport: 'HIKING', district: 'Bolu', venue: 'Gölcük Tabiat Parkı Yürüyüş Yolu' },
  { city: 'Gümüşhane', sport: 'CLIMBING', district: 'Torul', venue: 'Karaca & Torul Kaya Tırmanış Alanı' },
  { city: 'Antalya', sport: 'CLIMBING', district: 'Konyaaltı', venue: 'Geyikbayırı & Salon Tırmanış Merkezi' },
  { city: 'İstanbul', sport: 'CLIMBING', district: 'Kadıköy', venue: 'Kadıköy Boulder Tırmanış Salonu' },
];

function formatTitle(district, sport, hh, customIdx) {
  const spec = SPORT_SPECS[sport];
  if (sport === 'CUSTOM') {
    return `${district} ${CUSTOM_SPORT_NAMES[customIdx % CUSTOM_SPORT_NAMES.length]} Buluşması`.slice(0, 115);
  }
  const base = `${district} ${spec.label}`;
  if (hh < 12) return `${base} · Sabah`.slice(0, 115);
  if (hh >= 19 && !spec.label.includes('Akşam')) return `${base} · Akşam`.slice(0, 115);
  return base.slice(0, 115);
}

const DAYLIGHT_SPORTS = new Set([
  'RUNNING', 'HIKING', 'CYCLING', 'SKIING', 'SNOWBOARDING', 'ORIENTEERING',
  'SURFING', 'SAILING', 'DIVING', 'BEACH_VOLLEYBALL', 'ROWING', 'CANOEING',
  'TRIATHLON', 'GOLF', 'EQUESTRIAN', 'ATHLETICS', 'SKATEBOARDING', 'ROLLER_SKATING',
]);

function buildEvents(nowMs) {
  const eventsByProvince = new Map(PROVINCES.map(p => [p.city, []]));
  const provinceSports = new Map(PROVINCES.map(p => [p.city, new Set()]));
  const sportCounts = new Map(SPORTS.map(s => [s, 0]));

  // 1. Place curated entries first
  for (const item of CURATED_PLACEMENTS) {
    const prov = PROVINCES.find(p => p.city === item.city);
    if (!prov) throw new Error(`Unknown curated province: ${item.city}`);
    const list = eventsByProvince.get(prov.city);
    const used = provinceSports.get(prov.city);
    if (list.length >= prov.count || used.has(item.sport)) continue;
    used.add(item.sport);
    sportCounts.set(item.sport, (sportCounts.get(item.sport) ?? 0) + 1);
    list.push({ ...item, customIdx: list.length });
  }

  // 2. Ensure EVERY one of the 63 SPORTS appears at least 3 times (pick distinct provinces with spare capacity)
  const provinceCursor = { idx: 0 };
  const orderedProvinces = [...PROVINCES].sort((a, b) => (b.count - eventsByProvince.get(b.city).length) - (a.count - eventsByProvince.get(a.city).length));
  for (const sport of SPORTS) {
    let safety = 0;
    while ((sportCounts.get(sport) ?? 0) < 3 && safety < PROVINCES.length * 2) {
      safety++;
      const prov = orderedProvinces[provinceCursor.idx % orderedProvinces.length];
      provinceCursor.idx++;
      const list = eventsByProvince.get(prov.city);
      const used = provinceSports.get(prov.city);
      if (list.length >= prov.count || used.has(sport)) continue;
      used.add(sport);
      sportCounts.set(sport, (sportCounts.get(sport) ?? 0) + 1);
      const district = prov.districts[list.length % prov.districts.length];
      list.push({
        city: prov.city,
        sport,
        district,
        venue: null,
        customIdx: list.length,
      });
    }
  }

  // 3. Fill remaining province slots with diverse popular & mixed sports
  const fillerPool = [
    'FOOTBALL', 'TENNIS', 'BASKETBALL', 'VOLLEYBALL', 'RUNNING', 'PADEL',
    'TABLE_TENNIS', 'BADMINTON', 'SWIMMING', 'FUTSAL', 'FITNESS', 'PILATES_YOGA',
    'CYCLING', 'BOXING', 'KICKBOXING', 'BOWLING', 'ARCHERY', 'CHESS',
    'ESPORTS_FC', 'ESPORTS_VALORANT', 'HANDBALL', 'DARTS', 'BILLIARDS', 'SQUASH',
    'PICKLEBALL', 'CROSSFIT', 'ORIENTEERING', 'ATHLETICS', 'HIKING', 'CLIMBING',
  ];
  let poolIdx = 0;
  for (const prov of PROVINCES) {
    const list = eventsByProvince.get(prov.city);
    const used = provinceSports.get(prov.city);
    while (list.length < prov.count) {
      let chosen = null;
      // Prefer sports from pool (or least-used sports globally) not yet in this province
      for (let attempt = 0; attempt < fillerPool.length; attempt++) {
        const candidate = fillerPool[(poolIdx + attempt) % fillerPool.length];
        if (!used.has(candidate)) {
          chosen = candidate;
          poolIdx = (poolIdx + attempt + 1) % fillerPool.length;
          break;
        }
      }
      if (!chosen) {
        chosen = SPORTS.find(s => !used.has(s));
      }
      if (!chosen) break;
      used.add(chosen);
      sportCounts.set(chosen, (sportCounts.get(chosen) ?? 0) + 1);
      const district = prov.districts[list.length % prov.districts.length];
      list.push({
        city: prov.city,
        sport: chosen,
        district,
        venue: null,
        customIdx: list.length,
      });
    }
  }

  // 4. Materialize full DB records with dates 2026-12-20 .. 2026-12-29 (1-2 weeks ahead from 2026-12-13)
  const dayOptions = [20, 21, 22, 23, 24, 25, 26, 27, 28, 29];
  const timeSlots = [
    [10, 0], [11, 30], [14, 0], [16, 30], [18, 30], [19, 30], [20, 30], [21, 0],
  ];
  // Offsets kept <= ~0.015 deg (~1.5 km) so markers spread gently around the city center without going offshore
  const coordOffsets = [
    [0.004, 0.005], [-0.005, 0.004], [0.006, -0.004], [-0.004, -0.006],
    [0.009, 0.002], [-0.008, -0.003], [0.002, 0.009], [-0.003, -0.009],
  ];

  const createdAt = nowMs - 26 * 3600000; // 26h ago -> avoids engagement push spam to existing users
  const materialized = [];
  let seq = 0;

  for (const prov of PROVINCES) {
    const items = eventsByProvince.get(prov.city);
    items.forEach((item, idx) => {
      seq++;
      const spec = SPORT_SPECS[item.sport];
      const canonicalCity = canonicalTurkishCity(prov.city);
      const key = `${canonicalCity}:${item.sport}:${idx}`.toLowerCase();
      const eventId = deterministicUuid(`seed-event-v1:${key}`);
      const threadId = deterministicUuid(`seed-thread-v1:${key}`);

      const day = dayOptions[(seq + idx * 3) % dayOptions.length];
      const [hh, mm] = DAYLIGHT_SPORTS.has(item.sport)
        ? [[10, 0], [11, 30], [14, 0], [15, 30]][(seq + idx) % 4]
        : (item.sport.startsWith('ESPORTS_') ? [[20, 0], [20, 30], [21, 0]][idx % 3] : timeSlots[(seq + idx) % timeSlots.length]);

      const startsAt = Date.UTC(2026, 11, day, hh, mm) - TURKEY_OFFSET_MS;
      const endsAt = startsAt + spec.duration * 60000;

      const [dLat, dLon] = coordOffsets[idx % coordOffsets.length];
      const exactLat = Number((prov.lat + dLat).toFixed(4));
      const exactLon = Number((prov.lon + dLon).toFixed(4));
      const roundedLat = Math.round(exactLat * 100) / 100;
      const roundedLon = Math.round(exactLon * 100) / 100;

      const customSportName = item.sport === 'CUSTOM'
        ? CUSTOM_SPORT_NAMES[seq % CUSTOM_SPORT_NAMES.length]
        : null;
      const title = formatTitle(item.district, item.sport, hh, seq);
      const venue = item.venue ?? (spec.venueSuffix.startsWith('Online')
        ? spec.venueSuffix
        : `${item.district} ${spec.venueSuffix}`);

      const payload = {
        approvalRequired: false,
        emergency: false,
        title,
        sport: item.sport,
        venue,
        venueId: null,
        city: canonicalCity,
        area: item.district,
        durationMin: spec.duration,
        mode: 'SOCIAL',
        levelRange: 'Her seviye',
        minReliability: 0,
        verifiedOnly: false,
        description: `${canonicalCity} (${item.district}) · ${spec.desc}`,
        neededRoles: [],
        customSportName,
        networkScope: 'CITY',
        networkName: null,
        communityId: null,
        listingType: 'OPEN_MATCH',
        format: spec.format,
        gamePlatform: spec.gamePlatform ?? '',
        gameServer: spec.gameServer ?? '',
        voiceChannel: spec.voiceChannel ?? '',
        hostGameTag: spec.hostGameTag ?? '',
        pricePerPersonTry: spec.price,
      };

      materialized.push({
        eventId,
        threadId,
        sport: item.sport,
        capacity: spec.capacity,
        startsAt,
        endsAt,
        commitment: 5,
        city: canonicalCity,
        district: item.district,
        roundedLat,
        roundedLon,
        exactLat,
        exactLon,
        payload,
        createdAt,
      });
    });
  }

  return { materialized, sportCounts };
}

function assertCoverage({ materialized, sportCounts }) {
  const citiesCovered = new Set(materialized.map(e => e.city));
  if (citiesCovered.size !== 81) {
    throw new Error(`Expected 81 provinces, got ${citiesCovered.size}`);
  }
  for (const prov of PROVINCES) {
    const c = canonicalTurkishCity(prov.city);
    const list = materialized.filter(e => e.city === c);
    if (list.length < 3) {
      throw new Error(`Province ${c} has only ${list.length} events`);
    }
  }
  const sportsCovered = new Set(materialized.map(e => e.sport));
  if (sportsCovered.size !== SPORTS.length) {
    const missing = SPORTS.filter(s => !sportsCovered.has(s));
    throw new Error(`Missing sports (${missing.length}): ${missing.join(', ')}`);
  }
  for (const sport of SPORTS) {
    const cnt = sportCounts.get(sport) ?? 0;
    if (cnt < 3) {
      throw new Error(`Sport ${sport} appears only ${cnt} times (expected >= 3)`);
    }
  }
  const minStart = Date.UTC(2026, 11, 20, 6, 0);
  const maxStart = Date.UTC(2026, 11, 29, 21, 0);
  for (const ev of materialized) {
    if (ev.startsAt < minStart || ev.startsAt > maxStart) {
      throw new Error(`Event ${ev.payload.title} out of date window: ${new Date(ev.startsAt).toISOString()}`);
    }
    if (ev.payload.sport === 'CUSTOM' && (!ev.payload.customSportName || ev.payload.customSportName.length < 2)) {
      throw new Error(`CUSTOM event missing customSportName: ${ev.payload.title}`);
    }
    if (ev.payload.title.length < 3 || ev.payload.title.length > 120) {
      throw new Error(`Invalid title length: ${ev.payload.title}`);
    }
  }
}

async function ensureSystemHost(db, nowMs) {
  const hostId = deterministicUuid('seed-host:matchora-community');
  await db.run(
    "INSERT INTO users(id, subject, role, status, created_at) VALUES(?, ?, 'user', 'active', ?) ON CONFLICT(subject) DO NOTHING",
    [hostId, SYSTEM_HOST_SUBJECT, nowMs]
  );
  const user = await db.get('SELECT id FROM users WHERE subject=?', [SYSTEM_HOST_SUBJECT]);
  const privacy = JSON.stringify({
    dmPolicy: 'Kapalı',
    showInRankings: false,
    showReliability: true,
    approximateAreaOnly: true,
  });
  const notifications = JSON.stringify({
    quietHours: true,
    social: false,
    upcomingMatch: false,
    emergencyFill: false,
    weeklyDigest: false,
    rematch: false,
    marketing: false,
  });
  await db.run(
    'INSERT INTO preferences(user_id, privacy, notifications) VALUES(?, ?, ?) ON CONFLICT(user_id) DO UPDATE SET privacy=excluded.privacy, notifications=excluded.notifications',
    [user.id, privacy, notifications]
  );
  const profile = JSON.stringify({
    name: 'Matchora Spor Topluluğu',
    city: 'İstanbul',
    area: 'Kadıköy',
    bio: '81 ilde tüm spor branşlarında açık katılım ve sosyal maç buluşmaları.',
    birthYear: 1998,
    phone: '',
    email: '',
    skills: [{
      sport: 'FOOTBALL',
      level: 'INTERMEDIATE',
      position: '',
      rating: 1000,
      wonMatches: 0,
      verifiedMatches: 0,
      winRate: 0,
      localRank: null,
    }],
    campus: null,
    company: null,
    dominantSide: '',
    availability: [],
    jerseyNumber: null,
    avatarUploadId: null,
    skillArchive: {},
    verifications: ['BASIC'],
    reliability: 100,
    fairPlay: 5,
    verifiedMatches: 0,
    streakWeeks: 0,
  });
  await db.run(
    'INSERT INTO profiles(user_id, payload, version, updated_at) VALUES(?, ?, 1, ?) ON CONFLICT(user_id) DO UPDATE SET payload=excluded.payload, updated_at=excluded.updated_at',
    [user.id, profile, nowMs]
  );
  return user.id;
}

async function main() {
  if (!process.env.DATABASE_URL) {
    throw new Error('DATABASE_URL is missing in environment');
  }
  const nowMs = Date.now();
  const dataset = buildEvents(nowMs);
  assertCoverage(dataset);

  const store = await PostgresStore.open(process.env.DATABASE_URL);
  try {
    const hostId = await store.transaction(db => ensureSystemHost(db, nowMs - 26 * 3600000));

    // Batch inserts in chunks of 40 inside transactions for speed and safety
    const batchSize = 40;
    let totalUpserted = 0;
    for (let i = 0; i < dataset.materialized.length; i += batchSize) {
      const batch = dataset.materialized.slice(i, i + batchSize);
      await store.transaction(async db => {
        for (const ev of batch) {
          const payloadStr = JSON.stringify(ev.payload);
          await db.run(
            `INSERT INTO events(id, host_id, sport, status, capacity, starts_at, ends_at, commitment, city, district, latitude, longitude, payload, created_at)
             VALUES(?, ?, ?, 'PUBLISHED', ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
             ON CONFLICT(id) DO UPDATE SET
               sport=excluded.sport,
               capacity=excluded.capacity,
               starts_at=excluded.starts_at,
               ends_at=excluded.ends_at,
               commitment=excluded.commitment,
               city=excluded.city,
               district=excluded.district,
               latitude=excluded.latitude,
               longitude=excluded.longitude,
               payload=excluded.payload`,
            [
              ev.eventId, hostId, ev.sport, ev.capacity, ev.startsAt, ev.endsAt,
              ev.commitment, ev.city, ev.district, ev.roundedLat, ev.roundedLon,
              payloadStr, ev.createdAt,
            ]
          );
          await db.run(
            "INSERT INTO event_members(event_id, user_id, status, joined_at) VALUES(?, ?, 'joined', ?) ON CONFLICT(event_id, user_id) DO NOTHING",
            [ev.eventId, hostId, ev.createdAt]
          );
          await db.run(
            "INSERT INTO threads(id, kind, event_id, title, created_at) VALUES(?, 'EVENT', ?, ?, ?) ON CONFLICT(id) DO UPDATE SET title=excluded.title",
            [ev.threadId, ev.eventId, ev.payload.title, ev.createdAt]
          );
          await db.run(
            'INSERT INTO thread_members(thread_id, user_id) VALUES(?, ?) ON CONFLICT(thread_id, user_id) DO NOTHING',
            [ev.threadId, hostId]
          );
          await db.run(
            'INSERT INTO event_locations(event_id, latitude, longitude) VALUES(?, ?, ?) ON CONFLICT(event_id) DO UPDATE SET latitude=excluded.latitude, longitude=excluded.longitude',
            [ev.eventId, ev.exactLat, ev.exactLon]
          );
          totalUpserted++;
        }
      });
    }

    const summary = await store.get(
      `SELECT
         COUNT(*)::int AS active_events,
         COUNT(DISTINCT city)::int AS active_cities,
         COUNT(DISTINCT sport)::int AS active_sports
       FROM events
       WHERE status IN ('PUBLISHED','FILLING','FULL','IN_PROGRESS') AND ends_at > ?`,
      [nowMs]
    );
    console.log(JSON.stringify({
      seededCount: totalUpserted,
      citiesSeeded: new Set(dataset.materialized.map(e => e.city)).size,
      sportsSeeded: new Set(dataset.materialized.map(e => e.sport)).size,
      liveTotals: summary,
    }, null, 2));
  } finally {
    await store.close();
  }
}

main().catch(err => {
  console.error('Seed failed:', err.message);
  process.exit(1);
});
