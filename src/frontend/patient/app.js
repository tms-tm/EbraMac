'use strict';
/* PenReturn patient page. Holds no business logic: the Java server validates everything.
   Test hook: ?warn=5&reset=5&done=5 shortens the idle/success timers (seconds). */

/* All strings, order [en, bm, zh, ta].
   NOTE: bm, zh and ta are MACHINE DRAFTS. A fluent speaker must check each before the server lists the language. */
const LANGS = ['en', 'bm', 'zh', 'ta'];
const LANG_NAME = { en: 'English', bm: 'Bahasa Melayu', zh: '中文', ta: 'தமிழ்' };
const HTML_LANG = { en: 'en', bm: 'ms', zh: 'zh-CN', ta: 'ta' };
const TXT = {
  lang_label: ['Language', 'Bahasa', '语言', 'மொழி'],
  start_title: ['Return your pens', 'Pulangkan pen anda', '归还您的注射笔', 'உங்கள் பேனாக்களைத் திருப்பித் தாருங்கள்'],
  start_hint: [
    'I will ask one question at a time. You do not need your name or IC number.',
    'Saya akan tanya satu soalan pada satu masa. Anda tidak perlu nama atau nombor kad pengenalan.',
    '我会一次只问一个问题。您不需要提供姓名或身份证号码。',
    'ஒரு நேரத்தில் ஒரு கேள்வி மட்டும் கேட்பேன். உங்கள் பெயர் அல்லது அடையாள அட்டை எண் தேவையில்லை.'
  ],
  start_btn: ['Return pens', 'Pulangkan pen', '归还注射笔', 'பேனாக்களைத் திருப்பித் தருக'],
  staff_btn: ['Staff login', 'Log masuk kakitangan', '员工登录', 'பணியாளர் உள்நுழைவு'],
  mode_title: ['What are you returning?', 'Apa yang anda ingin pulangkan?', '您要归还什么？', 'எதைத் திருப்பித் தருகிறீர்கள்?'],
  mode_pens: ['Pens, with or without needles', 'Pen, dengan atau tanpa jarum', '注射笔（带或不带针头）', 'பேனாக்கள் (ஊசியுடன் அல்லது இல்லாமல்)'],
  mode_needles: ['I only have needles', 'Saya hanya ada jarum', '我只有针头', 'என்னிடம் ஊசிகள் மட்டுமே உள்ளன'],
  set_n: ['Pens set {n}', 'Set pen {n}', '第 {n} 组注射笔', 'பேனா தொகுப்பு {n}'],
  needle_q: ['Is a needle attached to the pen?', 'Adakah jarum dipasang pada pen?', '笔上装有针头吗？', 'பேனாவில் ஊசி பொருத்தப்பட்டுள்ளதா?'],
  yes: ['Yes', 'Ya', '是', 'ஆம்'],
  no: ['No', 'Tidak', '否', 'இல்லை'],
  unsure: ['Not sure', 'Tidak pasti', '不确定', 'உறுதியாகத் தெரியவில்லை'],
  count_q: ['How many pens like this?', 'Berapa banyak pen yang sama?', '这样的笔有几支？', 'இது போன்ற எத்தனை பேனாக்கள்?'],
  count_hint: ['Count only pens that are the same as each other.', 'Kira pen yang serupa antara satu sama lain sahaja.', '请只数彼此相同的笔。', 'ஒன்றுபோல் இருக்கும் பேனாக்களை மட்டும் எண்ணுங்கள்.'],
  num_hint: ['Tap the number to type it.', 'Ketik nombor untuk menaipnya.', '点击数字即可直接输入。', 'எண்ணைத் தட்டி நேரடியாக உள்ளிடுங்கள்.'],
  num_range: ['Enter a number from {min} to {max}.', 'Masukkan nombor dari {min} hingga {max}.', '请输入 {min} 到 {max} 之间的数字。', '{min} முதல் {max} வரை உள்ள எண்ணை உள்ளிடுங்கள்.'],
  next: ['Next', 'Seterusnya', '下一步', 'அடுத்து'],
  more_pens: ['More pens', 'Tambah pen', '增加', 'கூட்டு'],
  fewer_pens: ['Fewer pens', 'Kurangkan pen', '减少', 'குறை'],
  more_needles: ['More needles', 'Tambah jarum', '增加', 'கூட்டு'],
  fewer_needles: ['Fewer needles', 'Kurangkan jarum', '减少', 'குறை'],
  state_q: ['What state are the pens in?', 'Bagaimana keadaan pen ini?', '这些笔处于什么状态？', 'பேனாக்கள் எந்த நிலையில் உள்ளன?'],
  EMPTY: ['Empty', 'Kosong', '已用完', 'காலி'],
  PARTIAL: ['Partly used', 'Separa digunakan', '部分使用', 'பகுதி பயன்படுத்தப்பட்டது'],
  UNOPENED: ['Unopened', 'Belum dibuka', '未开封', 'திறக்கப்படாதது'],
  year_q: ['What year is the expiry date?', 'Apakah tahun tarikh luput?', '有效期是哪一年？', 'காலாவதி ஆண்டு எது?'],
  year_hint: ['Look for EXP or a date on the pen or the box.', 'Cari EXP atau tarikh pada pen atau kotak.', '请在笔或盒子上找 EXP 或日期。', 'பேனா அல்லது பெட்டியில் EXP அல்லது தேதியைப் பாருங்கள்.'],
  cant_read: ["I can't read it", 'Saya tidak dapat membacanya', '我看不清', 'என்னால் படிக்க முடியவில்லை'],
  month_q: ['Which month?', 'Bulan apa?', '哪个月？', 'எந்த மாதம்?'],
  months: [
    ['January', 'February', 'March', 'April', 'May', 'June', 'July', 'August', 'September', 'October', 'November', 'December'],
    ['Januari', 'Februari', 'Mac', 'April', 'Mei', 'Jun', 'Julai', 'Ogos', 'September', 'Oktober', 'November', 'Disember'],
    ['1月', '2月', '3月', '4月', '5月', '6月', '7月', '8月', '9月', '10月', '11月', '12月'],
    ['ஜனவரி', 'பிப்ரவரி', 'மார்ச்', 'ஏப்ரல்', 'மே', 'ஜூன்', 'ஜூலை', 'ஆகஸ்ட்', 'செப்டம்பர்', 'அக்டோபர்', 'நவம்பர்', 'டிசம்பர்']
  ],
  reason_q: ['Why are you returning these pens?', 'Mengapa anda memulangkan pen ini?', '您为什么要归还这些笔？', 'ஏன் இந்தப் பேனாக்களைத் திருப்பித் தருகிறீர்கள்?'],
  SIDE_EFFECTS: ['Side effects', 'Kesan sampingan', '副作用', 'பக்கவிளைவுகள்'],
  DOSE_CHANGE: ['My dose changed', 'Dos saya berubah', '我的剂量改变了', 'என் மருந்தளவு மாறியது'],
  EXPIRED: ['Expired', 'Telah tamat tempoh', '已过期', 'காலாவதியானது'],
  NO_LONGER_NEEDED: ['I no longer need them', 'Saya tidak lagi memerlukannya', '我不再需要', 'இனி தேவையில்லை'],
  OTHER: ['Another reason', 'Sebab lain', '其他原因', 'வேறு காரணம்'],
  more_q: ['Do you have other pens that are different?', 'Adakah anda mempunyai pen lain yang berbeza?', '您还有其他不同的笔吗？', 'வேறுபட்ட மற்ற பேனாக்கள் உங்களிடம் உள்ளதா?'],
  more_yes: ['Yes, add other pens', 'Ya, tambah pen lain', '是，再添加', 'ஆம், மேலும் சேர்க்க'],
  more_no: ["No, that's all", 'Tidak, itu sahaja', '不，就这些', 'இல்லை, அவ்வளவுதான்'],
  loose_q: ['How many loose needles do you have?', 'Berapa banyak jarum longgar yang anda ada?', '您有几根单独的针头？', 'தனியான ஊசிகள் எத்தனை உள்ளன?'],
  loose_q_only: ['How many needles do you have?', 'Berapa banyak jarum yang anda ada?', '您有几根针头？', 'உங்களிடம் எத்தனை ஊசிகள் உள்ளன?'],
  loose_hint: ['A rough count is fine. Keep needles in a closed hard container and tell the pharmacist.', 'Anggaran pun boleh. Simpan jarum dalam bekas keras yang bertutup dan beritahu ahli farmasi.', '大概数一下即可。请把针头放在有盖的硬容器里，并告诉药剂师。', 'தோராயமாகக் கூறினாலும் போதும். ஊசிகளை மூடிய கடினமான பெட்டியில் வைத்து, மருந்தாளரிடம் சொல்லுங்கள்.'],
  summary_title: ['Check your answers', 'Semak jawapan anda', '请核对您的答案', 'உங்கள் பதில்களைச் சரிபார்க்கவும்'],
  pens_n: ['Pens: {n}', 'Pen: {n}', '笔：{n} 支', 'பேனாக்கள்: {n}'],
  lbl_needle: ['Needle attached', 'Jarum dipasang', '装有针头', 'ஊசி பொருத்தப்பட்டது'],
  lbl_state: ['State', 'Keadaan', '状态', 'நிலை'],
  lbl_expiry: ['Expiry', 'Tarikh luput', '有效期', 'காலாவதி'],
  lbl_reason: ['Reason', 'Sebab', '原因', 'காரணம்'],
  needles_row: ['Loose needles', 'Jarum longgar', '单独的针头', 'தனி ஊசிகள்'],
  needles_only_row: ['Needles', 'Jarum', '针头', 'ஊசிகள்'],
  expiry_unreadable: ['Cannot read it', 'Tidak dapat dibaca', '看不清', 'படிக்க முடியவில்லை'],
  expiry_none: ['Not needed', 'Tidak diperlukan', '不需要', 'தேவையில்லை'],
  change: ['Change', 'Ubah', '修改', 'மாற்று'],
  submit: ['Submit', 'Hantar', '提交', 'சமர்ப்பி'],
  sending: ['Sending…', 'Sedang dihantar…', '正在提交…', 'அனுப்பப்படுகிறது…'],
  side_notice: [
    'Please tell the pharmacist about the side effects. Do not stop or change your medicine on your own. Ask your prescriber.',
    'Sila beritahu ahli farmasi tentang kesan sampingan itu. Jangan berhenti atau tukar ubat anda sendiri. Tanya preskriber anda.',
    '请把副作用告诉药剂师。不要自行停药或更改药物。请咨询开药的医生。',
    'பக்கவிளைவுகளைப் பற்றி மருந்தாளரிடம் சொல்லுங்கள். நீங்களாகவே மருந்தை நிறுத்தவோ மாற்றவோ வேண்டாம். உங்களுக்கு மருந்து எழுதிய மருத்துவரிடம் கேளுங்கள்.'
  ],
  guidance: ['Do not put needles in the pen box. If you brought needles, tell the pharmacist.', 'Jangan masukkan jarum ke dalam kotak pen. Jika anda membawa jarum, beritahu ahli farmasi.', '请不要把针头放进注射笔回收箱。如果您带了针头，请告诉药剂师。', 'ஊசிகளைப் பேனா பெட்டியில் போடாதீர்கள். ஊசிகளைக் கொண்டு வந்திருந்தால், மருந்தாளரிடம் சொல்லுங்கள்.'],
  done_title: ['Your number', 'Nombor anda', '您的号码', 'உங்கள் எண்'],
  done_give: ['Show this number to the pharmacist.', 'Tunjukkan nombor ini kepada ahli farmasi.', '请把这个号码给药剂师看。', 'இந்த எண்ணை மருந்தாளரிடம் காட்டுங்கள்.'],
  done_btn: ['Done', 'Selesai', '完成', 'முடிந்தது'],
  remove: ['Remove', 'Buang', '删除', 'நீக்கு'],
  remove_title: ['Remove these pens?', 'Buang pen ini?', '删除这些笔？', 'இந்தப் பேனாக்களை நீக்கவா?'],
  remove_text: ['This set of pens will be taken out of your return.', 'Set pen ini akan dikeluarkan daripada pemulangan anda.', '这一组笔将从您的归还中移除。', 'இந்தப் பேனா தொகுப்பு உங்கள் திருப்பித் தரலிலிருந்து நீக்கப்படும்.'],
  remove_yes: ['Yes, remove', 'Ya, buang', '是，删除', 'ஆம், நீக்கு'],
  remove_no: ['No, keep them', 'Tidak, simpan', '否，保留', 'இல்லை, வைத்திரு'],
  back: ['Back', 'Kembali', '返回', 'பின்'],
  home: ['Start over', 'Mula semula', '重新开始', 'மீண்டும் தொடங்கு'],
  confirm_title: ['Start over?', 'Mula semula?', '重新开始？', 'மீண்டும் தொடங்கவா?'],
  confirm_text: ['Your answers will be removed.', 'Jawapan anda akan dipadam.', '您的答案将被清除。', 'உங்கள் பதில்கள் அழிக்கப்படும்.'],
  confirm_yes: ['Yes, start over', 'Ya, mula semula', '是，重新开始', 'ஆம், மீண்டும் தொடங்கு'],
  confirm_no: ['No, go back', 'Tidak, kembali', '否，返回', 'இல்லை, திரும்பு'],
  idle_title: ['Are you still there?', 'Adakah anda masih di situ?', '您还在吗？', 'நீங்கள் இன்னும் இருக்கிறீர்களா?'],
  idle_text: ['For privacy, this screen will clear soon.', 'Untuk privasi, skrin ini akan dikosongkan tidak lama lagi.', '为保护隐私，本屏幕即将清除。', 'தனியுரிமைக்காக, இந்தத் திரை விரைவில் அழிக்கப்படும்.'],
  idle_cont: ['I need more time', 'Saya perlukan masa lagi', '我需要更多时间', 'எனக்கு இன்னும் நேரம் வேண்டும்'],
  prep_title: ['First, take the needle off', 'Mula-mula, tanggalkan jarum', '请先取下针头', 'முதலில் ஊசியைக் கழற்றுங்கள்'],
  prep_text: [
    'Unscrew the needle at home and put it in your sharps container. Bring the pen without the needle.',
    'Pusing dan tanggalkan jarum di rumah, kemudian masukkan ke dalam bekas benda tajam anda. Bawa pen tanpa jarum.',
    '请在家里拧下针头，放进您的利器盒。只带回不带针头的注射笔。',
    'வீட்டிலேயே ஊசியைத் திருகிக் கழற்றி, கூர்மையான பொருள் பெட்டியில் போடுங்கள். ஊசி இல்லாமல் பேனாவைக் கொண்டு வாருங்கள்.'
  ],
  prep_except: [
    'Needle still on? That is OK. Keep the cap on and show the pen to the pharmacist.',
    'Jarum masih ada? Tidak mengapa. Biarkan penutup dipasang dan tunjukkan pen kepada ahli farmasi.',
    '针头还在笔上？没关系。请盖好针帽，把笔拿给药剂师看。',
    'ஊசி இன்னும் உள்ளதா? பரவாயில்லை. மூடியைப் போட்டு வைத்து, பேனாவை மருந்தாளரிடம் காட்டுங்கள்.'
  ],
  needle_hint: [
    'Best is no needle. If one is still on, choose Yes.',
    'Terbaik tanpa jarum. Jika masih ada, pilih Ya.',
    '最好不带针头。如果还在笔上，请选“是”。',
    'ஊசி இல்லாமல் இருப்பது சிறந்தது. இன்னும் இருந்தால், ஆம் என்பதைத் தேர்ந்தெடுங்கள்.'
  ],
  attached_note: [
    'Some pens still have a needle. Keep the cap on. Do not put them in the return box. Show them to the pharmacist.',
    'Sesetengah pen masih ada jarum. Biarkan penutup dipasang. Jangan masukkan ke dalam kotak pemulangan. Tunjukkan kepada ahli farmasi.',
    '有些笔还装着针头。请盖好针帽，不要放进回收箱，拿给药剂师看。',
    'சில பேனாக்களில் இன்னும் ஊசி உள்ளது. மூடியைப் போட்டு வையுங்கள். திருப்பித் தரும் பெட்டியில் போடாதீர்கள். மருந்தாளரிடம் காட்டுங்கள்.'
  ],
  receipt_head: ['PenReturn ticket', 'Tiket PenReturn', 'PenReturn 号码单', 'PenReturn சீட்டு'],
  receipt_note: [
    'No name or IC number is kept with this ticket.',
    'Tiada nama atau nombor kad pengenalan disimpan bersama tiket ini.',
    '此号码单不保存姓名或身份证号码。',
    'இந்தச் சீட்டுடன் பெயரோ அடையாள அட்டை எண்ணோ சேமிக்கப்படுவதில்லை.'
  ],
  idle_text_done: [
    'Has the pharmacist seen your number? For privacy, this screen will clear soon.',
    'Sudahkah ahli farmasi melihat nombor anda? Untuk privasi, skrin ini akan dikosongkan tidak lama lagi.',
    '药剂师看到您的号码了吗？为保护隐私，本屏幕即将清除。',
    'மருந்தாளர் உங்கள் எண்ணைப் பார்த்தாரா? தனியுரிமைக்காக, இந்தத் திரை விரைவில் அழிக்கப்படும்.'
  ],
  idle_clear: ['Clear the screen now', 'Kosongkan skrin sekarang', '立即清除屏幕', 'இப்போதே திரையை அழி'],
  step_n: ['Step {n} of 4', 'Langkah {n} daripada 4', '第 {n} 步，共 4 步', 'படி {n} / 4'],
  st_pens: ['Your pens', 'Pen anda', '您的注射笔', 'உங்கள் பேனாக்கள்'],
  st_needles: ['Needles', 'Jarum', '针头', 'ஊசிகள்'],
  st_check: ['Check', 'Semak', '核对', 'சரிபார்ப்பு'],
  st_number: ['Your number', 'Nombor anda', '您的号码', 'உங்கள் எண்'],
  snd_btn: ['Sound', 'Bunyi', '声音', 'ஒலி'],
  snd_title: ['Sound and words', 'Bunyi dan perkataan', '声音和文字', 'ஒலியும் சொற்களும்'],
  snd_blips: ['Soft sounds', 'Bunyi lembut', '轻柔提示音', 'மென்மையான ஒலிகள்'],
  snd_voice: ['Read questions aloud', 'Bacakan soalan dengan kuat', '朗读问题', 'கேள்விகளைப் படித்துக் காட்டு'],
  snd_off: ['No sound', 'Tiada bunyi', '无声音', 'ஒலி இல்லை'],
  snd_blips_s: ['soft', 'lembut', '轻柔', 'மென்மை'],
  snd_voice_s: ['read aloud', 'baca kuat', '朗读', 'படித்தல்'],
  snd_off_s: ['off', 'tutup', '关', 'இல்லை'],
  still_btn: ['Keep the words and Kenya still', 'Jangan gerakkan perkataan dan Kenya', '文字和 Kenya 保持不动', 'சொற்களும் Kenya-வும் அசையாமல் இருக்கட்டும்'],
  snd_novoice: [
    'This computer cannot read {lang} aloud. The words stay on the screen.',
    'Komputer ini tidak dapat membaca {lang} dengan kuat. Perkataan kekal pada skrin.',
    '这台电脑无法朗读{lang}。文字会一直显示在屏幕上。',
    'இந்தக் கணினியால் {lang} மொழியைப் படித்துக் காட்ட முடியாது. சொற்கள் திரையில் இருக்கும்.'
  ],
  ask_btn: ['Ask a question', 'Tanya soalan', '提问', 'கேள்வி கேளுங்கள்'],
  chat_title: ['Ask a question', 'Tanya soalan', '提问', 'கேள்வி கேளுங்கள்'],
  chat_hint: [
    'Ask about returning pens or storing needles. Do not type names or IC numbers.',
    'Tanya tentang memulangkan pen atau menyimpan jarum. Jangan taip nama atau nombor kad pengenalan.',
    '可询问归还注射笔或存放针头的问题。请不要输入姓名或身份证号码。',
    'பேனாக்களைத் திருப்பித் தருவது அல்லது ஊசிகளைச் சேமிப்பது பற்றிக் கேளுங்கள். பெயர் அல்லது அடையாள அட்டை எண்ணைத் தட்டச்சு செய்யாதீர்கள்.'
  ],
  chat_label: ['Your question (up to 200 letters)', 'Soalan anda (sehingga 200 huruf)', '您的问题（最多 200 个字符）', 'உங்கள் கேள்வி (200 எழுத்துகள் வரை)'],
  chat_send: ['Send question', 'Hantar soalan', '发送问题', 'கேள்வியை அனுப்பு'],
  chat_empty: ['Please type a question first.', 'Sila taip soalan dahulu.', '请先输入问题。', 'முதலில் ஒரு கேள்வியைத் தட்டச்சு செய்யுங்கள்.'],
  chat_wait: ['Please wait…', 'Sila tunggu…', '请稍候…', 'காத்திருக்கவும்…'],
  chat_answer: ['Answer', 'Jawapan', '回答', 'பதில்'],
  chat_urgent: ['Urgent', 'Segera', '紧急', 'அவசரம்'],
  v_start: ['Use voice', 'Guna suara', '使用语音', 'குரலைப் பயன்படுத்து'],
  v_stop: ['Stop voice', 'Henti suara', '停止语音', 'குரலை நிறுத்து'],
  v_note: [
    "Voice needs internet and your browser's speech service.",
    'Suara memerlukan internet dan perkhidmatan pertuturan pelayar anda.',
    '语音功能需要网络和浏览器的语音服务。',
    'குரலுக்கு இணையமும் உலாவியின் பேச்சுச் சேவையும் தேவை.'
  ],
  v_listening: ['Listening.', 'Sedang mendengar.', '正在聆听。', 'கேட்கிறது.'],
  v_none: ["I didn't understand.", 'Saya tidak faham.', '我没有听懂。', 'எனக்குப் புரியவில்லை.'],
  v_one: ['One step at a time, please.', 'Satu langkah pada satu masa.', '请一次只做一步。', 'ஒரு நேரத்தில் ஒரு படி மட்டும்.'],
  v_tap: ['Please tap “{x}” to confirm.', 'Sila tekan “{x}” untuk mengesahkan.', '请点按“{x}”确认。', 'உறுதிப்படுத்த “{x}” என்பதைத் தட்டவும்.'],
  v_mean: ['Did you mean “{x}”? Tap it or say yes.', 'Adakah anda maksudkan “{x}”? Tekan atau sebut ya.', '您是指“{x}”吗？请点按或说“是”。', '“{x}” என்று சொன்னீர்களா? தட்டவும் அல்லது ஆம் என்று சொல்லவும்.'],
  v_set: ['Number: {n}. Say next, or tap Next.', 'Nombor: {n}. Sebut seterusnya, atau tekan Seterusnya.', '数量：{n}。请说“下一步”或点按“下一步”。', 'எண்: {n}. அடுத்து என்று சொல்லவும் அல்லது தட்டவும்.'],
  v_say_number: ['Say a number, or next.', 'Sebut nombor, atau seterusnya.', '请说一个数字，或说“下一步”。', 'ஓர் எண்ணை அல்லது அடுத்து என்று சொல்லவும்.'],
  v_blocked: ['The microphone is not available. Please tap the buttons.', 'Mikrofon tidak tersedia. Sila tekan butang.', '无法使用麦克风。请点按按钮。', 'ஒலிவாங்கி கிடைக்கவில்லை. பொத்தான்களைத் தட்டவும்.'],
  v_offline: ['Voice is not working. It needs internet. Please tap the buttons.', 'Suara tidak berfungsi. Internet diperlukan. Sila tekan butang.', '语音无法使用，需要网络。请点按按钮。', 'குரல் வேலை செய்யவில்லை. இணையம் தேவை. பொத்தான்களைத் தட்டவும்.'],
  err_see: ['Please see the pharmacist.','Sila berjumpa ahli farmasi.', '请找药剂师。', 'தயவுசெய்து மருந்தாளரைப் பாருங்கள்.'],
  err_expiry: ['Check the date or choose another reason.', 'Semak tarikh atau pilih sebab lain.', '请检查日期，或选择其他原因。', 'தேதியைச் சரிபாருங்கள் அல்லது வேறு காரணத்தைத் தேர்ந்தெடுங்கள்.'],
  err_empty: ['Empty pens cannot be expired. Please choose another reason.', 'Pen kosong tidak boleh dipilih sebagai tamat tempoh. Sila pilih sebab lain.', '已用完的笔不能选“已过期”。请选择其他原因。', 'காலி பேனாக்களுக்கு "காலாவதியானது" என்பதைத் தேர்ந்தெடுக்க முடியாது. வேறு காரணத்தைத் தேர்ந்தெடுங்கள்.'],
  err_generic: [
    'Something is not right. Please check your answers or see the pharmacist.',
    'Ada yang tidak kena. Sila semak jawapan anda atau berjumpa ahli farmasi.',
    '出了点问题。请检查您的答案，或找药剂师。',
    'ஏதோ சரியில்லை. உங்கள் பதில்களைச் சரிபாருங்கள் அல்லது மருந்தாளரைப் பாருங்கள்.'
  ]
};

const QS = new URLSearchParams(location.search);
const secs = (k, d) => (+QS.get(k) > 0 ? +QS.get(k) : d) * 1000;
// ASSUMPTIONS to test with older volunteers: 90s before the warning, 30s of warning, 120s on the ticket screen.
const WARN_MS = secs('warn', 90), RESET_MS = secs('reset', 30), DONE_MS = secs('done', 120);
const MAX_GROUPS = 5;
/* Sound and words. Every reset goes back to these, so one patient's choice never carries to the next.
   The counter can change the default: ?sound=off|blips|voice and ?text=still. */
const SND0 = ['off', 'blips', 'voice'].includes(QS.get('sound')) ? QS.get('sound') : 'blips';
let still0 = QS.get('text') === 'still' || matchMedia('(prefers-reduced-motion: reduce)').matches;
let snd = SND0, still = still0;
let motionOK = false; // true once the server allows it (PATIENT_MOTION in config.txt); the first screen at boot stays still

let allowed = ['en'];
let chatLangs = []; // from the server; the chatbot is English and Bahasa Melayu only
let micLangs = []; // from the server; voice is English and Bahasa Melayu only
let S, nav;
let sid = 0; // bumped on every reset so late network replies are ignored
let idleWarned = false;

function fresh(lang) {
  sid++;
  S = { lang: lang || 'en', groups: [], draft: {}, draftGi: null, needleOnly: false, looseNeedles: null, loose: 0,
        year: null, toSummary: false, sending: false, err: '', visitNo: '' };
  nav = [{ n: 'start' }];
}

const li = () => Math.max(0, LANGS.indexOf(S.lang));
function t(key, vars) {
  let s = TXT[key][li()];
  for (const k in vars || {}) s = s.replace('{' + k + '}', vars[k]);
  return s;
}

/* ---------- tiny DOM helper ---------- */
function h(tag, attrs, ...kids) {
  const el = document.createElement(tag);
  for (const k in attrs || {}) {
    const v = attrs[k];
    if (v === false || v == null) continue;
    if (k === 'onclick') el.addEventListener('click', v);
    else if (k === 'class') el.className = v;
    else el.setAttribute(k, v === true ? '' : v);
  }
  for (const kid of kids.flat(Infinity)) if (kid != null && kid !== false) el.append(kid.nodeType ? kid : document.createTextNode(kid));
  return el;
}
function tick() {
  const NS = 'http://www.w3.org/2000/svg';
  const s = document.createElementNS(NS, 'svg'), p = document.createElementNS(NS, 'path');
  for (const [k, v] of [['viewBox', '0 0 24 24'], ['width', '28'], ['height', '28'], ['class', 'tick'], ['aria-hidden', 'true']]) s.setAttribute(k, v);
  for (const [k, v] of [['d', 'M4 12.5l5.5 5.5L20 6.5'], ['fill', 'none'], ['stroke', 'currentColor'], ['stroke-width', '3.5'], ['stroke-linecap', 'round'], ['stroke-linejoin', 'round']]) p.setAttribute(k, v);
  s.append(p);
  return s;
}
/* Line icons (no emoji). Fixed markup written here, never built from data. */
const ICON = {
  // a pen with its needle unscrewed and set apart
  needleoff: '<path d="M8 40l16-16 8 8-16 16H8z" stroke-width="3.5"/><path d="M24 24l6-6 8 8-6 6" stroke-width="3.5"/><path d="M42 14l4-4m2 6l6-6" stroke-width="3.5"/><path d="M40 8l16 16" stroke-width="2.5" stroke-dasharray="3 4"/>',
  warn: '<path d="M32 8L4 56h56z" stroke-width="5"/><path d="M32 26v14M32 47v1" stroke-width="6"/>',
  info: '<circle cx="32" cy="32" r="26" stroke-width="5"/><path d="M32 29v17M32 19v1" stroke-width="6"/>',
  lang: '<circle cx="32" cy="32" r="26" stroke-width="4.5"/><path d="M6 32h52M32 6c-10 12-10 40 0 52M32 6c10 12 10 40 0 52" stroke-width="4"/>',
  sound: '<path d="M8 24h10l14-12v40L18 40H8z" stroke-width="4.5"/><path d="M42 22c5 6 5 14 0 20M50 14c10 10 10 26 0 36" stroke-width="4.5"/>',
  mute: '<path d="M8 24h10l14-12v40L18 40H8z" stroke-width="4.5"/><path d="M42 24l16 16M58 24L42 40" stroke-width="4.5"/>'
};
/* The mascot, Kenya: a rhinoceros hornbill in a teal bandana (after the PenReturn team's Kenya, redrawn here as
   flat paper cutouts). Faces right, towards the speech bubble. Still poses only; aria-hidden; no screen depends on it. */
const POSE = { start: 'wave', mode: 'point', needle: 'point', count: 'idle', state: 'think', year: 'think', month: 'think',
  reason: 'idle', more: 'idle', loose: 'idle', summary: 'point', success: 'cheer', fail: 'think', chat: 'think' };
const KB = 'class="k-dark"', KY = 'class="k-yel"';
const WING = {
  rest: '<path ' + KB + ' d="M40 104C28 128 36 156 58 162C60 140 58 118 52 102Z"/><path class="k-band" d="M37 136l20 4"/>',
  wave: '<path ' + KB + ' d="M46 102C22 94 10 66 20 50C34 58 48 80 58 100Z"/><path class="k-band" d="M22 62l14 8"/>',
  point: '<path ' + KB + ' d="M66 112C92 102 124 96 150 104C132 116 102 124 70 128Z"/><path class="k-band" d="M118 104l4 14"/>',
  think: '<path ' + KB + ' d="M58 124C74 114 94 98 102 86C110 94 98 116 74 132Z"/><circle class="k-cloud" cx="134" cy="34" r="5"/><circle class="k-cloud" cx="148" cy="18" r="8"/>',
  cheer: '<path ' + KB + ' d="M46 102C24 82 16 52 26 36C40 48 50 74 58 98Z"/><path ' + KB + ' d="M110 100C132 82 142 54 136 38C122 50 112 74 104 98Z"/>'
};
function mascot(pose, smile) {
  const glad = smile || pose === 'cheer';
  const tpl = document.createElement('template');
  tpl.innerHTML = '<svg class="kenya" viewBox="0 0 160 190" aria-hidden="true" focusable="false">' +
    '<path ' + KB + ' d="M108 156L150 170L138 180L102 170Z"/><path class="k-band" d="M124 162l-6 12"/>' +
    '<rect class="k-foot" x="64" y="168" width="16" height="12" rx="5"/><rect class="k-foot" x="88" y="168" width="16" height="12" rx="5"/>' +
    '<ellipse ' + KB + ' cx="80" cy="122" rx="42" ry="52"/><ellipse class="k-white" cx="88" cy="132" rx="26" ry="38"/>' +
    (pose === 'point' || pose === 'think' ? '' : WING.rest) +
    '<circle ' + KB + ' cx="84" cy="64" r="30"/><ellipse class="k-white" cx="94" cy="68" rx="18" ry="20"/>' +
    '<path ' + KY + ' d="M104 64C118 54 142 56 154 78C140 72 124 74 108 80Z"/><path class="k-yel2" d="M108 80C124 76 140 76 152 82C138 88 122 90 106 86Z"/>' +
    '<path ' + KY + ' d="M74 42C76 26 100 22 120 30C138 36 150 50 152 64C140 56 124 52 108 56C94 58 78 54 74 42Z"/>' +
    (glad ? '<path class="k-ink" d="M95 62q5-6 10 0"/>' : '<circle class="k-eye" cx="100" cy="62" r="5"/><circle class="k-white0" cx="102" cy="60" r="1.7"/>') +
    '<ellipse class="k-blush" cx="102" cy="74" rx="5" ry="3"/>' +
    '<path class="k-scarf" d="M60 88Q86 100 112 86L110 98Q86 110 62 100Z"/><path class="k-scarf" d="M90 98L80 116L100 110Z"/>' +
    (pose === 'rest' || pose === 'idle' ? '' : '<g class="k-wing">' + WING[pose] + '</g>') + '</svg>';
  return tpl.content.firstChild;
}
function icon(name, size) {
  const tpl = document.createElement('template');
  tpl.innerHTML = '<svg class="ico" viewBox="0 0 64 64" width="' + (size || 32) + '" height="' + (size || 32) + '" aria-hidden="true" focusable="false" fill="none" stroke="currentColor" stroke-linecap="round" stroke-linejoin="round">' + ICON[name] + '</svg>';
  return tpl.content.firstChild;
}
// data-opt is the option id the server's voice tables use (SpeechMatcher)
const choice = (label, selected, onclick, opt) =>
  h('button', { type: 'button', class: 'btn choice', 'aria-pressed': selected ? 'true' : 'false', 'data-opt': opt, onclick }, tick(), h('span', null, label));

/* ---------- navigation ---------- */
function go(n, gi, extra) {
  if (n === 'summary') { const i = nav.findIndex(e => e.n === 'summary'); if (i >= 0) nav.length = i; S.toSummary = false; }
  nav.push(Object.assign({ n, gi: gi == null ? S.draftGi : gi }, extra));
  stepFwd = true; // only a step forward turns Kenya; Back is instant
  show();
}
function back() {
  if (nav.length > 1) nav.pop();
  show();
}
function loadDraft(gi) {
  if (gi == null || S.draftGi === gi) return;
  S.draft = gi < S.groups.length ? Object.assign({}, S.groups[gi]) : {};
  S.draftGi = gi;
}
function startEdit(gi) { S.draftGi = null; S.toSummary = true; go('needle', gi); }
function newGroup() {
  S.draftGi = null;
  if (S.groups.length >= MAX_GROUPS) return afterGroups();
  go('needle', S.groups.length);
}
function afterGroups() { go(S.looseNeedles === null ? 'loose' : 'summary'); }
function resetAll() { micOff(); snd = SND0; still = still0; helloNext = true; fresh(allowed.includes('en') ? 'en' : allowed[0]); hideModal(); idleWarned = false; show(); }

/* ---------- screens ---------- */
const view = {};
/* The same four steps every time, so the patient can see how far there is to go. */
const STEP = { mode: 1, needle: 1, count: 1, state: 1, year: 1, month: 1, reason: 1, more: 1, loose: 2, summary: 3 };
const STEPS = ['st_pens', 'st_needles', 'st_check', 'st_number'];
const progress = n => h('div', { class: 'progress' },
  h('ol', { 'aria-hidden': 'true' }, STEPS.map((_, i) => h('li', { class: i + 1 < n ? 'done' : i + 1 === n ? 'now' : null }))),
  h('p', null, t('step_n', { n }) + ': ' + t(STEPS[n - 1])));
const kicker = gi => h('p', { class: 'kicker' }, t('set_n', { n: gi + 1 }));
const h1 = text => h('h1', { tabindex: '-1' }, text);
function takeErr() { const m = S.err; S.err = ''; return m ? h('p', { class: 'alert', role: 'alert' }, m) : null; }

view.start = () => {
  const c = [
    h1(t('start_title')), h('p', { class: 'hint' }, t('start_hint')),
    h('button', { type: 'button', class: 'btn primary big', 'data-opt': 'start', onclick: () => go('mode') }, t('start_btn')),
    chatLangs.includes(S.lang) && h('button', { type: 'button', class: 'btn big second', 'data-opt': 'ask', onclick: openChat }, t('ask_btn'))
  ];
  if (allowed.length > 1) {
    c.push(h('section', { class: 'langs', 'aria-labelledby': 'lh' },
      h('h2', { id: 'lh' }, t('lang_label')),
      h('div', { class: 'stack' }, allowed.map(l => choice(LANG_NAME[l], l === S.lang, () => { S.lang = l; show(); }, 'lang_' + l)))));
  }
  c.push(h('p', { class: 'staff' }, h('a', { class: 'btn', href: '/staff/index.html' }, t('staff_btn'))));
  return c;
};

/* Teach the norm first: needle off at home. An attached needle is a handled exception, never a rule broken. */
const prepCard = () => h('section', { class: 'prep', 'aria-labelledby': 'prep-h' },
  icon('needleoff', 64), h('h2', { id: 'prep-h' }, t('prep_title')), h('p', null, t('prep_text')),
  h('p', { class: 'except' }, t('prep_except')));

view.mode = () => [
  h1(t('mode_title')),
  prepCard(),
  h('div', { class: 'stack' },
    choice(t('mode_pens'), false, () => { S.needleOnly = false; newGroup(); }, 'pens'),
    choice(t('mode_needles'), false, () => { S.needleOnly = true; S.groups = []; S.looseNeedles = null; S.loose = 1; go('loose'); }, 'needles'))
];

view.needle = e => {
  loadDraft(e.gi);
  return [kicker(e.gi), h1(t('needle_q')), h('p', { class: 'hint' }, t('needle_hint')),
    h('div', { class: 'stack' }, [['YES', 'yes'], ['NO', 'no'], ['UNSURE', 'unsure']].map(([v, k]) =>
      choice(t(k), S.draft.needle === v, () => { S.draft.needle = v; go('count', e.gi); }, v)))];
};

/* Stepper: [-] number [+], optional [-10] [+10] row. The number can also be typed. Buttons disable at the limits.
   A typed number outside the limits is never changed silently: it is refused and Next stays off. */
function stepper(value, set, min, max, lessKey, moreKey, ten, next) {
  const num = h('input', { class: 'num', type: 'text', inputmode: 'numeric', autocomplete: 'off', maxlength: '3', 'aria-label': t('num_hint') });
  const bad = h('p', { class: 'alert', role: 'alert' });
  bad.hidden = true;
  num.value = value;
  const valid = ok => { bad.hidden = ok; bad.textContent = ok ? '' : t('num_range', { min, max }); num.setAttribute('aria-invalid', String(!ok)); next.disabled = !ok; };
  num.addEventListener('focus', () => num.select());
  num.addEventListener('input', () => {
    clearSuggestion();
    num.value = num.value.replace(/\D/g, '');
    const v = Number(num.value), ok = num.value !== '' && v >= min && v <= max;
    if (ok) { value = v; set(value); live.textContent = value; sync(); }
    if (num.value === '') { bad.hidden = true; next.disabled = true; } else valid(ok);
  });
  num.addEventListener('blur', () => { if (num.value === '') { num.value = value; valid(true); } });
  num.addEventListener('keydown', ev => { if (ev.key === 'Enter' && !next.disabled) { ev.preventDefault(); next.click(); } });
  const live = h('span', { class: 'sr', role: 'status' }, String(value));
  const mk = (label, aria, d) => h('button', { type: 'button', class: 'btn', 'aria-label': aria, onclick: () => { clearSuggestion(); upd(d); } }, label);
  const btns = [[mk('−', t(lessKey), -1), -1], [mk('+', t(moreKey), 1), 1]];
  if (ten) btns.push([mk('−10', t(lessKey) + ' (10)', -10), -10], [mk('+10', t(moreKey) + ' (10)', 10), 10]);
  function upd(d) {
    value = Math.max(min, Math.min(max, value + d));
    set(value); num.value = value; live.textContent = value; valid(true); sync();
  }
  function sync() { for (const [b, d] of btns) b.disabled = d < 0 ? value + d < min && value <= min : value + d > max && value >= max; }
  sync();
  setStep = v => upd(v - value);
  return [h('p', { class: 'hint' }, t('num_hint')), h('div', { class: 'stepper' }, btns[0][0], num, btns[1][0]), bad, live,
    ten ? h('div', { class: 'quick' }, btns[2][0], btns[3][0]) : null, next];
}

view.count = e => {
  loadDraft(e.gi);
  if (!S.draft.penCount) S.draft.penCount = 1;
  return [kicker(e.gi), h1(t('count_q')), h('p', { class: 'hint' }, t('count_hint')),
    stepper(S.draft.penCount, v => { S.draft.penCount = v; }, 1, 20, 'fewer_pens', 'more_pens', false,
      h('button', { type: 'button', class: 'btn primary', 'data-opt': 'next', onclick: () => go('state', e.gi) }, t('next')))];
};

view.state = e => {
  loadDraft(e.gi);
  return [kicker(e.gi), h1(t('state_q')),
    h('div', { class: 'stack' }, ['EMPTY', 'PARTIAL', 'UNOPENED'].map(v =>
      choice(t(v), S.draft.condition === v, () => {
        S.draft.condition = v;
        if (v === 'EMPTY') {
          S.draft.expiryMonth = 'NONE';
          if (S.draft.reason === 'EXPIRED') delete S.draft.reason;
          go('reason', e.gi);
        } else {
          if (S.draft.expiryMonth === 'NONE') delete S.draft.expiryMonth;
          go('year', e.gi);
        }
      }, v)))];
};

view.year = e => {
  loadDraft(e.gi);
  const y0 = new Date().getFullYear() - 5, years = [];
  for (let y = y0; y <= y0 + 13; y++) years.push(y); // 5 years back to 8 years ahead
  const cur = /^\d{4}-/.test(S.draft.expiryMonth || '') ? +S.draft.expiryMonth.slice(0, 4) : null;
  return [kicker(e.gi), takeErr(), h1(t('year_q')), h('p', { class: 'hint' }, t('year_hint')),
    h('div', { class: 'grid', style: 'margin-bottom:18px' }, years.map(y => choice(String(y), cur === y, () => go('month', e.gi, { year: y }), 'y' + y))),
    choice(t('cant_read'), S.draft.expiryMonth === 'UNREADABLE', () => { S.draft.expiryMonth = 'UNREADABLE'; if (S.draft.reason === 'EXPIRED') delete S.draft.reason; go('reason', e.gi); }, 'cant_read')];
};

/* A past expiry month preselects "Expired" (the patient can still change it). A pen is valid to the end of its month.
   Only a screen default: Java still checks the answer. */
function suggestReason(month) {
  const now = new Date();
  const past = month < now.getFullYear() + '-' + String(now.getMonth() + 1).padStart(2, '0');
  if (past && !S.draft.reason) S.draft.reason = 'EXPIRED';
  else if (!past && S.draft.reason === 'EXPIRED') delete S.draft.reason;
}

view.month = e => {
  loadDraft(e.gi);
  const sel = S.draft.expiryMonth || '';
  return [kicker(e.gi), h1(t('month_q') + ' (' + e.year + ')'),
    h('div', { class: 'grid' }, TXT.months[li()].map((m, i) => {
      const v = e.year + '-' + String(i + 1).padStart(2, '0');
      return choice(m, sel === v, () => { S.draft.expiryMonth = v; suggestReason(v); go('reason', e.gi); }, 'm' + (i + 1));
    }))];
};

view.reason = e => {
  loadDraft(e.gi);
  const opts = ['SIDE_EFFECTS', 'DOSE_CHANGE', 'EXPIRED', 'NO_LONGER_NEEDED', 'OTHER']
    .filter(r => !(r === 'EXPIRED' && S.draft.condition === 'EMPTY'));
  const pick = r => {
    S.draft.reason = r;
    S.groups[e.gi] = Object.assign({}, S.draft);
    if (S.toSummary) go('summary');
    else if (S.groups.length < MAX_GROUPS) go('more', e.gi);
    else afterGroups();
  };
  return [kicker(e.gi), takeErr(), h1(t('reason_q')),
    h('div', { class: 'stack' }, opts.map(r => choice(t(r), S.draft.reason === r, () => pick(r), r))),
    opts.includes(S.draft.reason) && h('button', { type: 'button', class: 'btn primary', 'data-opt': 'next', onclick: () => pick(S.draft.reason) }, t('next'))];
};

view.more = () => [
  h1(t('more_q')),
  h('div', { class: 'stack' },
    choice(t('more_yes'), false, () => newGroup(), 'more_yes'),
    choice(t('more_no'), false, afterGroups, 'more_no'))
];

view.loose = () => {
  const min = S.needleOnly ? 1 : 0;
  if (S.loose < min) S.loose = min;
  return [h1(t(S.needleOnly ? 'loose_q_only' : 'loose_q')), h('p', { class: 'hint' }, t('loose_hint')),
    stepper(S.loose, v => { S.loose = v; }, min, 100, 'fewer_needles', 'more_needles', true,
      h('button', { type: 'button', class: 'btn primary', 'data-opt': 'next', onclick: () => { S.looseNeedles = S.loose; go('summary'); } }, t('next')))];
};

function fmtExpiry(v) {
  const m = /^(\d{4})-(\d{2})$/.exec(v || '');
  return m ? TXT.months[li()][+m[2] - 1] + ' ' + m[1] : String(v || '');
}

view.summary = () => {
  const rows = S.groups.map((g, i) => {
    const exp = g.expiryMonth === 'NONE' ? t('expiry_none') : g.expiryMonth === 'UNREADABLE' ? t('expiry_unreadable') : fmtExpiry(g.expiryMonth);
    const line = (k, v) => h('dd', null, h('span', null, t(k) + ': '), v);
    return h('li', { class: 'row' },
      h('dl', null, h('dt', null, t('pens_n', { n: g.penCount })),
        line('lbl_needle', t(g.needle === 'YES' ? 'yes' : g.needle === 'NO' ? 'no' : 'unsure')),
        line('lbl_state', t(g.condition)), line('lbl_expiry', exp), line('lbl_reason', t(g.reason))),
      h('div', { class: 'acts' },
        h('button', { type: 'button', class: 'btn', onclick: () => startEdit(i), 'aria-label': t('change') + ': ' + t('pens_n', { n: g.penCount }) }, t('change')),
        h('button', { type: 'button', class: 'btn', onclick: () => askRemove(i), 'aria-label': t('remove') + ': ' + t('pens_n', { n: g.penCount }) }, t('remove'))));
  });
  const nk = S.needleOnly ? 'needles_only_row' : 'needles_row';
  rows.push(h('li', { class: 'row' },
    h('dl', null, h('dt', null, t(nk)), h('dd', null, String(S.looseNeedles || 0))),
    h('button', { type: 'button', class: 'btn', onclick: () => { S.loose = S.looseNeedles || 0; go('loose'); }, 'aria-label': t('change') + ': ' + t(nk) }, t('change'))));
  return [takeErr(), h1(t('summary_title')), h('ul', { class: 'rows' }, rows),
    S.groups.some(g => g.needle === 'YES') && h('p', { class: 'note', role: 'note' }, icon('warn', 32), h('span', null, t('attached_note'))),
    S.groups.some(g => g.reason === 'SIDE_EFFECTS') && h('p', { class: 'note', role: 'note' }, icon('info', 32), h('span', null, t('side_notice'))),
    h('p', { class: 'note plain' }, icon('info', 32), h('span', null, t('guidance'))),
    h('button', { type: 'button', class: 'btn primary', id: 'submit', 'data-opt': 'submit', onclick: submitVisit }, t('submit'))];
};

/* The anonymous ticket: only the day's number, the date and what to do. Nothing about the pens is repeated here. */
view.success = () => [
  h('div', { class: 'ticket' }, mascot('cheer'), h('section', { class: 'receipt', 'aria-labelledby': 'tk' },
    h('p', { class: 'r-head' }, t('receipt_head') + ', ' + new Date().toLocaleDateString(HTML_LANG[S.lang], { day: 'numeric', month: 'long', year: 'numeric' })),
    h('h1', { id: 'tk', tabindex: '-1' }, t('done_title')),
    h('p', { class: 'visit' }, S.visitNo),
    h('p', { class: 'give' }, t('done_give')),
    h('hr'),
    h('p', { class: 'small' }, t('guidance')),
    h('p', { class: 'small hint', style: 'margin-top:12px' }, t('receipt_note')))),
  h('button', { type: 'button', class: 'btn primary', 'data-opt': 'done', onclick: resetAll }, t('done_btn'))
];

view.fail = () => [h1(t('err_see'))];

/* ---------- chatbot: one question, one reply. Closing (Back) returns to the same step; the return is untouched. ---------- */
function openChat() {
  S.chat = { q: '', busy: false, reply: null, err: '' }; // always empty: nobody sees an earlier question
  go('chat');
}
function chatReply(r) {
  const urgent = r.kind === 'urgent';
  return h('section', { id: 'reply', tabindex: '-1', class: urgent ? 'alert' : 'note plain' },
    h('h2', null, urgent ? [icon('warn', 32), t('chat_urgent')] : t('chat_answer')),
    h('p', null, r.text),
    r.placard ? h('div', { class: 'placard' }, r.placard) : null);
}
view.chat = () => {
  const c = S.chat;
  const box = h('textarea', { id: 'q', class: 'field', rows: '3', maxlength: '200', readonly: c.busy });
  box.value = c.q;
  box.addEventListener('input', () => { c.q = box.value; c.typed = true; });
  return [h1(t('chat_title')), h('p', { class: 'hint' }, t('chat_hint')),
    c.err ? h('p', { class: 'alert', role: 'alert' }, c.err) : null,
    h('label', { for: 'q' }, t('chat_label')), box,
    h('button', { type: 'button', class: 'btn primary', disabled: c.busy, onclick: sendQuestion }, t(c.busy ? 'chat_wait' : 'chat_send')),
    c.reply ? chatReply(c.reply) : null];
};
async function sendQuestion() {
  const c = S.chat, mine = sid;
  if (c.busy) return;
  c.reply = null;
  c.typed = false;
  c.err = c.q.trim() ? '' : t('chat_empty');
  if (c.err) return show(true);
  c.busy = true; say(t('chat_wait')); show(true);
  const ctl = new AbortController();
  const timeout = setTimeout(() => ctl.abort(), 20000);
  let j = null;
  try {
    const r = await fetch('/api/chat', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ language: S.lang, question: c.q }), signal: ctl.signal });
    j = await r.json();
  } catch (_) { j = null; }
  clearTimeout(timeout);
  if (mine !== sid || S.chat !== c) return; // reset or reopened while waiting
  c.busy = false;
  c.reply = j && j.ok === true && typeof j.text === 'string' ? j : { kind: 'error', text: t('err_see') };
  if (nav[nav.length - 1].n !== 'chat') return; // closed while waiting
  show(true);
  say(c.reply.text);
  const el = document.getElementById('reply');
  el.focus({ preventScroll: true });
  el.scrollIntoView({ block: 'start' });
  if ((mic || snd === 'voice') && !modalKind) speak(c.reply.text);
}

/* ---------- render ---------- */
// keepIdle: a redraw that is not the patient's doing (a tap or key has already restarted the countdown)
function show(keepIdle) {
  const e = nav[nav.length - 1];
  viewNo++; pending = null; setStep = null;
  stopSpeaking();
  if (!micHere()) micOff();
  else if (rec && rec.lang !== REC_LANG[S.lang]) { pauseRec(); listen(); }
  document.documentElement.lang = HTML_LANG[S.lang];
  const canAsk = chatLangs.includes(S.lang) && !['start', 'chat', 'success', 'fail'].includes(e.n);
  const band = h('header', { class: 'band' }, h('div', { class: 'band-in' }, h('p', { class: 'brand' }, 'PenReturn'),
    h('div', { class: 'tools' },
      micHere() && h('button', { type: 'button', class: 'btn ask', id: 'mic', 'aria-pressed': mic ? 'true' : 'false', 'aria-describedby': 'vnote', onclick: toggleMic }, t(mic ? 'v_stop' : 'v_start')),
      h('button', { type: 'button', class: 'btn ask', onclick: askSound }, icon(snd === 'off' ? 'mute' : 'sound', 28), t('snd_btn') + ': ' + t('snd_' + snd + '_s')),
      canAsk && h('button', { type: 'button', class: 'btn ask', onclick: openChat }, t('ask_btn')))));
  const main = h('main', { class: 'wrap' }, micHere() && voiceBox(), view[e.n](e));
  if (POSE[e.n] && e.n !== 'success') main.prepend(scene(main, POSE[e.n], e.n === 'start'));
  if (STEP[e.n]) main.prepend(progress(STEP[e.n]));
  if (snd === 'voice' && !canRead()) {
    const n = h('p', { class: 'note plain novoice', role: 'note' }, icon('info', 32), h('span', null, t('snd_novoice', { lang: LANG_NAME[S.lang] })));
    const sc = main.querySelector('.scene');
    if (sc) sc.after(n); else main.prepend(n);
  }
  dropMotion();
  document.getElementById('app').replaceChildren(band, main);
  typing = null; marks = [];
  const fwd = stepFwd, greet = helloNext;
  stepFwd = false;
  if (lineFor !== e || lineLang !== S.lang) { // a new step or language, not a redraw of the same one
    lineFor = e; lineLang = S.lang;
    const line = main.querySelector('.bubble h1'), box = main.querySelector('.kbox');
    let wait = 0;
    if (moving() && box) {
      if (e.n === 'start' && greet) { helloNext = false; wait = hello(box); }
      else if (fwd && lastPose && !CALM.includes(e.n)) { turnIn(box, lastPose); wait = 2 * TURN_MS; }
    }
    if (moving() && e.n === 'success') { // the receipt comes out once, then the words type
      play(main.querySelector('.ticket'), [{ transform: 'translateY(-40px)', opacity: 0 }, { transform: 'none', opacity: 1 }],
        { duration: 450, easing: 'cubic-bezier(.2, .8, .3, 1)', fill: 'backwards' });
      wait = 450;
    }
    if (snd === 'voice') readScreen();
    else if (line && !still && e.n !== 'fail') typeLine(line, wait);
  }
  lastPose = POSE[e.n] && e.n !== 'success' ? POSE[e.n] : null;
  const bar = document.getElementById('bar');
  bar.replaceChildren();
  const ended = e.n === 'success' || e.n === 'fail';
  bar.hidden = e.n === 'start';
  if (e.n === 'start') endStaffSession();
  if (e.n !== 'start') {
    if (e.n !== 'success') bar.append(h('button', { type: 'button', class: 'btn', onclick: back }, t('back')));
    if (allowed.length > 1 && !ended) bar.append(h('button', { type: 'button', class: 'btn', onclick: askLang }, icon('lang', 28), t('lang_label')));
    bar.append(h('button', { type: 'button', class: 'btn', 'data-opt': 'start_over', onclick: ended ? resetAll : askHome }, t('home')));
  }
  const heading = main.querySelector('h1');
  if (heading) heading.focus({ preventScroll: true });
  window.scrollTo(0, 0);
  if (keepIdle !== true) bump();
}

/* Showing the start page ends any staff session (spec 4.1). Failure is ignored: the server also expires it. */
function endStaffSession() {
  fetch('/api/staff/logout', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: '{}' }).catch(() => {});
}
// "Back" from the staff pages can restore this page from the browser cache without running show()
window.addEventListener('pageshow', e => { if (e.persisted && nav[nav.length - 1].n === 'start') endStaffSession(); });

/* ---------- modal (start over, idle warning) ---------- */
function showModal(kind, title, text, buttons) {
  const m = document.getElementById('modal');
  viewNo++; pending = null; modalKind = kind;
  stopSpeaking();
  m.replaceChildren(h('div', { class: 'dialog', role: 'alertdialog', 'aria-modal': 'true', 'aria-labelledby': 'mt', 'aria-describedby': 'md' },
    h('h2', { id: 'mt' }, title), h('p', { id: 'md' }, text), h('p', { id: 'mmsg', class: 'vmsg', role: 'status' }),
    h('div', { class: 'stack' }, buttons.map((b, i) => {
      const el = b.pressed != null ? choice(b.label, b.pressed, b.fn, b.opt)
        : h('button', { type: 'button', class: 'btn' + (i === 0 ? ' primary' : ''), 'data-opt': b.opt, onclick: b.fn }, b.label);
      el.disabled = !!b.disabled;
      return el;
    }))));
  m.hidden = false;
  for (const id of ['app', 'bar']) document.getElementById(id).inert = true;
  m.querySelector('button').focus();
}
function hideModal() {
  const m = document.getElementById('modal');
  if (modalKind) { viewNo++; pending = null; modalKind = null; stopSpeaking(); }
  m.hidden = true; m.replaceChildren();
  for (const id of ['app', 'bar']) document.getElementById(id).inert = !!S.sending;
}
function askRemove(i) {
  showModal('remove', t('remove_title'), t('remove_text'), [
    { opt: 'remove_no', label: t('remove_no'), fn: () => { hideModal(); const x = document.querySelector('h1'); if (x) x.focus(); } },
    { opt: 'remove_yes', label: t('remove_yes'), fn: () => {
      hideModal();
      S.groups.splice(i, 1); S.draftGi = null; S.toSummary = false;
      nav = [{ n: 'start' }, { n: 'mode' }];
      if (S.groups.length === 0 && !S.looseNeedles) { S.looseNeedles = null; S.needleOnly = false; return go('needle', 0); }
      if (S.groups.length === 0) S.needleOnly = true; // only needles remain
      go('summary');
    } }]);
}
/* The comic panel: Kenya beside a speech bubble holding the step's kicker, question (the h1) and its hint. */
function scene(main, pose, big) {
  const q = main.querySelector('h1'), bubble = h('div', { class: 'bubble' });
  const before = q.previousElementSibling, after = q.nextElementSibling;
  if (before && before.classList.contains('kicker')) bubble.append(before);
  bubble.append(q);
  if (after && after.classList.contains('hint')) bubble.append(after);
  return h('section', { class: big ? 'scene big' : 'scene' }, h('div', { class: 'kbox' }, mascot(pose)), bubble);
}
/* ---------- Kenya's moves ----------
   Paper, not rubber: Kenya turns edge-on like a cutout, the ticket slides out of its slot. No squash, no loops.
   Each move has a job, plays once, uses only transform and opacity (cheap on an old PC) inside a fixed box, and
   is over before the patient has to read:
   - turn (0.32 s): after a tapped answer Kenya smiles, turns edge-on and turns back with the next question's
     pose. Then the question types. It says "got it, next".
   - ticket (0.45 s): the ticket slides down once. It says "this is yours".
   - goodbye wave (1.3 s): only on the start screen after a reset, so the patient who just finished is waved off.
   Calm screens never move: the needle card, the needle question, loose needles, checking answers, "see the
   pharmacist" and the chatbot. Kenya just shows the right pose there.
   Everything stops when config.txt says PATIENT_MOTION=off, the computer asks for reduced motion, or the patient
   picks "Keep the words and Kenya still"; the poses still change. Any tap or key ends a move at its last frame. */
const CALM = ['mode', 'needle', 'loose', 'summary', 'fail', 'chat'];
const TURN_MS = 160;
let anims = [], stepFwd = false, helloNext = false, lastPose = null;
const moving = () => motionOK && !still;
function play(el, frames, opts) {
  const a = el.animate(frames, opts);
  anims.push(a);
  const out = () => { anims = anims.filter(x => x !== a); };
  a.addEventListener('finish', out); a.addEventListener('cancel', out);
  return a;
}
function settle() { for (const a of anims.slice()) a.finish(); } // a tap: jump every move to its last frame
function dropMotion() { for (const a of anims.slice()) a.cancel(); anims = []; } // the screen is being replaced
const EDGE = 'perspective(700px) rotateY(';
function turnIn(box, fromPose) {
  const back = box.firstChild, front = mascot(fromPose, true);
  box.append(front);
  play(front, [{ transform: EDGE + '0deg)' }, { transform: EDGE + '84deg)' }], { duration: TURN_MS, easing: 'ease-in', fill: 'forwards' })
    .finished.then(() => front.remove(), () => front.remove());
  play(back, [{ transform: EDGE + '-84deg)' }, { transform: EDGE + '0deg)' }], { duration: TURN_MS, delay: TURN_MS, easing: 'ease-out', fill: 'backwards' });
}
function hello(box) {
  const k = box.firstChild, wing = k.querySelector('.k-wing');
  play(k, [{ transform: 'scaleY(.2)', opacity: 0 }, { transform: 'scaleY(1.04)', opacity: 1, offset: .7 }, { transform: 'none', opacity: 1 }],
    { duration: 420, easing: 'ease-out', fill: 'backwards' });
  if (wing) play(wing, [{ transform: 'rotate(0)' }, { transform: 'rotate(-16deg)' }, { transform: 'rotate(0)' }, { transform: 'rotate(-16deg)' }, { transform: 'rotate(0)' }],
    { duration: 600, delay: 420, easing: 'ease-in-out' });
  return 1020; // the start line types after the wave, never beside it
}

/* ---------- Kenya's line ----------
   Only the question in the bubble types in, fast (at most 0.9 s), and any tap or key finishes it at once. Hints,
   needle cards, notes, warnings, errors and the ticket never move. The buttons work from the first moment.
   The real text stays in the element the whole time, so a screen reader hears it once and nothing shifts;
   an aria-hidden copy laid exactly over it does the showing (and the word highlight when read aloud). */
function inkOn(el, ghost) {
  const text = el.textContent, a = document.createTextNode(ghost ? '' : text), m = h('mark'), b = h('span', { class: ghost ? 'ghost' : null }, ghost ? text : '');
  el.replaceChildren(h('span', { class: 'real' }, text), h('span', { class: 'ink', 'aria-hidden': 'true' }, a, m, b));
  el.classList.add('inked');
  return { el, text, set(i, j) { a.data = text.slice(0, i); m.textContent = text.slice(i, j); b.textContent = text.slice(j); } };
}
function inkOff(el) {
  const k = el.querySelector(':scope > .ink');
  if (k) k.remove();
  el.classList.remove('inked');
}
// Whole letters only: a Tamil vowel sign or a Chinese character is never cut in half. Without Segmenter, whole words.
function letters(text) {
  if (window.Intl && Intl.Segmenter) return Array.from(new Intl.Segmenter(HTML_LANG[S.lang], { granularity: 'grapheme' }).segment(text), s => s.segment);
  return text.split(/(?<=\s)/);
}
let typing = null, lineFor = null, lineLang = '';
function typeLine(el, wait = 0) {
  const ink = inkOn(el, true), parts = letters(ink.text), ends = [];
  let n = 0;
  for (const p of parts) ends.push(n += p.length);
  const dur = Math.min(900, parts.length * 30), t0 = performance.now() + wait;
  let shown = 0, lastBlip = -1e9;
  const job = typing = { done() { if (typing === job) typing = null; inkOff(el); } };
  const step = now => {
    if (typing !== job) return;
    if (now < t0) return requestAnimationFrame(step); // Kenya is still turning
    const k = Math.min(parts.length, Math.floor((now - t0) / dur * parts.length) + 1);
    for (; shown < k; shown++) {
      // one soft blip per word (every second character in Chinese), never closer than 70 ms
      const word = /\S/.test(parts[shown]) && (shown === 0 || /\s/.test(parts[shown - 1]) || (S.lang === 'zh' && shown % 2 === 0));
      if (word && now - lastBlip > 70) { lastBlip = now; blip(shown); }
    }
    ink.set(ends[k - 1], ends[k - 1]);
    if (k >= parts.length) return job.done();
    requestAnimationFrame(step);
  };
  requestAnimationFrame(step);
  setTimeout(job.done, wait + dur + 400); // a hidden or busy tab must still end with the whole text showing
}
const finishTyping = () => { if (typing) typing.done(); };

/* Soft blips: low-to-mid notes (330-392 Hz, where age-related hearing loss bites least), 70 ms each with no
   click at the start, quiet, and only while the question types, so never more than about a second per screen.
   The browser allows sound only after the first tap, so the very first screen types in silence. */
let actx = null;
function audioOn() {
  const AC = window.AudioContext || window.webkitAudioContext;
  if (!actx && AC) try { actx = new AC(); } catch (_) { actx = null; }
  if (actx && actx.state === 'suspended') actx.resume().catch(() => {});
}
const BLIP_HZ = [349, 392, 330, 370];
function blip(i) {
  if (snd !== 'blips' || mic || !actx || actx.state !== 'running') return; // with the mic on, the page must not hear itself
  const t0 = actx.currentTime, o = actx.createOscillator(), g = actx.createGain();
  o.type = 'triangle';
  o.frequency.value = BLIP_HZ[i % BLIP_HZ.length];
  g.gain.setValueAtTime(0.0001, t0);
  g.gain.exponentialRampToValueAtTime(0.12, t0 + 0.012);
  g.gain.exponentialRampToValueAtTime(0.0001, t0 + 0.07);
  o.connect(g); g.connect(actx.destination);
  o.start(t0); o.stop(t0 + 0.08);
}
['pointerdown', 'keydown'].forEach(ev => document.addEventListener(ev, () => { audioOn(); finishTyping(); settle(); }, { capture: true, passive: true }));

/* Read aloud: the whole text is on screen from the start and the voice reads it. Where the voice reports each word
   (local Windows voices do; Google's online voices do not) that word is marked as it is said. Without those reports
   nothing is marked: a guessed mark that drifts from the voice would be worse than none. */
let marks = [];
function clearMarks() { for (const m of marks) inkOff(m.ink.el); marks = []; }
function readScreen() {
  const main = document.querySelector('#app main');
  const mine = [];
  let text = '', again = null;
  const parts = [];
  for (const el of main.querySelectorAll('.bubble h1, .bubble .hint, .receipt h1, .visit, .give, .prep h2, .prep p, .note > span, p.alert')) {
    const words = el.textContent.trim(); // read before inkOn: after it the element holds its text twice
    if (el.closest('[hidden]') || !words) continue;
    if (el.matches('.bubble h1, .bubble .hint')) mine.push({ ink: inkOn(el, false), from: text.length });
    if (!again && el.matches('.bubble h1')) again = { text: words, from: text.length }; // Kenya asks the question once more
    parts.push({ text: words, from: text.length });
    text += words + (/[.?!。？！]$/.test(words) ? ' ' : '. ');
  }
  const said = speak(text, true, (ci, cl) => {
    if (marks !== mine) return;
    for (const m of mine) {
      const i = ci - m.from, len = m.ink.text.length;
      if (i >= 0 && i < len) m.ink.set(i, i + (cl || (/^\S+/.exec(m.ink.text.slice(i)) || [''])[0].length));
      else m.ink.set(len, len);
    }
  }, again, parts);
  marks = mine;
  if (!said) clearMarks();
}
/* Kenya's natural voice: MP3 clips made ahead of time by penreturn.VoiceClips with ILMU text-to-speech, one per fixed
   line in English, Malay and Chinese (ILMU has no Tamil voice). They come from this computer's own server, so they
   play offline and nothing is sent anywhere. A reading with any line that has no clip (a ticket number, a chatbot
   reply) uses the computer's voice for the whole of it, so one reading never switches voice. ?voice=... skips them. */
const ILMU_LANG = { en: 'en', bm: 'ms', zh: 'zh' };
let clipVoice = '', clips = new Set();
fetch('/voice/index.txt').then(r => r.ok ? r.text() : '').then(txt => {
  const lines = txt.split(/\r?\n/).filter(l => l && l[0] !== '#');
  clipVoice = lines.shift() || '';
  clips = new Set(lines);
}).catch(() => { /* no clips: the computer's voice only */ });
function fnv(s) { // the same hash as VoiceClips.hash in Java
  let x = 0x811c9dc5;
  for (let i = 0; i < s.length; i++) x = Math.imul(x ^ s.charCodeAt(i), 16777619) >>> 0;
  return x.toString(16).padStart(8, '0');
}
function clipFor(text) {
  const p = ILMU_LANG[S.lang];
  if (!clipVoice || !p || QS.get('voice')) return null;
  const k = fnv(clipVoice + '|' + p + '|' + text.trim());
  return clips.has(S.lang + '|' + k) ? '/voice/' + S.lang + '/' + k + '.mp3' : null;
}
const hasClips = () => !!clipVoice && !QS.get('voice') && [...clips].some(c => c.startsWith(S.lang + '|'));
const canRead = () => !!voiceFor(S.lang) || hasClips();
function voiceFor(lang) {
  const tts = window.speechSynthesis, p = TTS_LANG[lang];
  if (!tts || !p) return null;
  // ?voice=<part of a name> picks one; then voices on this computer (they work offline and send nothing away), the
  // natural-sounding ones first (Windows and Edge "Natural" voices), then the computer's default
  const pick = (QS.get('voice') || '').toLowerCase();
  const rank = v => (pick && v.name.toLowerCase().includes(pick) ? 8 : 0) + (v.localService ? 4 : 0) + (/natural|neural/i.test(v.name) ? 2 : 0) + (v.default ? 1 : 0);
  return tts.getVoices().filter(v => v.lang.toLowerCase().split(/[-_]/)[0] === p).sort((a, b) => rank(b) - rank(a))[0] || null;
}
/* One dialog for sound and moving words. Choosing is a tap, so the browser lets the page speak straight after. */
function askSound() {
  const v = canRead();
  const set = fn => () => { fn(); lineFor = null; hideModal(); show(); };
  showModal('sound', t('snd_title'), v ? '' : t('snd_novoice', { lang: LANG_NAME[S.lang] }), [
    { opt: 'snd_blips', label: t('snd_blips'), pressed: snd === 'blips', fn: set(() => { snd = 'blips'; }) },
    { opt: 'snd_voice', label: t('snd_voice'), pressed: snd === 'voice', disabled: !v, fn: set(() => { snd = 'voice'; }) },
    { opt: 'snd_off', label: t('snd_off'), pressed: snd === 'off', fn: set(() => { snd = 'off'; }) },
    { opt: 'still', label: t('still_btn'), pressed: still, fn: set(() => { still = !still; }) }]);
}

/* Language can change at any step; the answers stay. */
function askLang() {
  showModal('lang', t('lang_label'), '', allowed.map(l => ({ opt: 'lang_' + l, label: LANG_NAME[l], fn: () => {
    S.lang = l; hideModal(); show();
  } })));
}
function askHome() {
  showModal('confirm', t('confirm_title'), t('confirm_text'), [
    { opt: 'confirm_no', label: t('confirm_no'), fn: () => { hideModal(); const x = document.querySelector('h1'); if (x) x.focus(); } },
    { opt: 'confirm_yes', label: t('confirm_yes'), fn: resetAll }]);
}
document.addEventListener('keydown', ev => {
  if (ev.key === 'Escape' && !document.getElementById('modal').hidden && !idleWarned) hideModal();
});

/* ---------- idle: warn after WARN_MS, reset RESET_MS later (not on the success screen).
   The countdown stands still while the page speaks or speech is being heard; an open mic alone does not stop it. ---------- */
let idleTimer, idleFn = null, idleLeft = 0, idleFrom = 0, idlePaused = false;
function runIdle() {
  if (!idleFn || idlePaused) return;
  idleFrom = Date.now();
  idleTimer = setTimeout(idleFn, Math.max(0, idleLeft));
}
function armIdle(ms, fn) { clearTimeout(idleTimer); idleFn = fn; idleLeft = ms; if (fn) runIdle(); }
function syncIdle() {
  const p = (speaking && speechHolds) || hearing;
  if (p === idlePaused) return;
  idlePaused = p;
  if (!p) { idleLeft = Math.max(idleLeft, 3000); return runIdle(); } // a moment to act after the voice stops
  clearTimeout(idleTimer);
  if (idleFn) idleLeft -= Date.now() - idleFrom;
}
/* Why it resets: a half-finished return must not be finished by the next person at a shared counter, and the
   ticket screen shows that someone returned insulin pens. The warning is spoken (where the browser has a voice for
   the language) and its countdown stands still while it speaks. */
function bump() {
  if (idleWarned) return;
  const n = nav[nav.length - 1].n;
  // the start page has nothing to clear, but an unattended mic is still switched off
  if (n === 'start') return armIdle(WARN_MS + RESET_MS, mic ? micOff : null);
  const done = n === 'success';
  armIdle(done ? DONE_MS : WARN_MS, () => {
    idleWarned = true;
    const text = t(done ? 'idle_text_done' : 'idle_text');
    showModal('idle', t('idle_title'), text, [
      { opt: 'continue', label: t('idle_cont'), fn: () => { idleWarned = false; hideModal(); const x = document.querySelector('h1'); if (x) x.focus(); bump(); } },
      { opt: 'start_over', label: t('idle_clear'), fn: resetAll }]);
    armIdle(RESET_MS, resetAll);
    const said = [t('idle_title'), text, t('idle_cont')], parts = [];
    let all = '';
    for (const x of said) { parts.push({ text: x, from: all.length }); all += x + (/[.?!。？！]$/.test(x) ? ' ' : '. '); }
    speak(all, true, null, null, parts);
  });
}
['pointerdown', 'pointermove', 'keydown', 'input', 'wheel', 'touchstart'].forEach(ev => document.addEventListener(ev, bump, { passive: true }));

/* ---------- voice (en, bm). The browser turns speech into text; Java (/api/match) decides what it means.
   Submit, start over, done and removing pens are never done by voice: the button is only pointed at.
   No audio or text is kept. Everything works by touch without any of this. ---------- */
const SR = window.SpeechRecognition || window.webkitSpeechRecognition;
const REC_LANG = { en: 'en-US', bm: 'ms-MY' };
const TTS_LANG = { en: 'en', bm: 'ms', zh: 'zh', ta: 'ta' }; // reading aloud only; listening stays en and bm
const TAP_ONLY = ['submit', 'start_over', 'done', 'confirm_yes', 'remove_yes'];
let clip = null; // the voice clip playing now
let mic = false, rec = null, speaking = false, hearing = false, hearTimer, speakTimer, utterance = 0;
let modalKind = null, pending = null, setStep = null, viewNo = 0, askingView = -1;
let speechHolds = true, rereadView = -1; // reading out after unheard speech never holds the idle countdown

const micHere = () => !!SR && micLangs.includes(S.lang) && !!REC_LANG[S.lang];
const modalOpen = () => !document.getElementById('modal').hidden;
const root = () => document.getElementById(modalOpen() ? 'modal' : 'app');
// the bar's Start over button counts too (success and fail screens)
const optButton = id => root().querySelector('[data-opt="' + id + '"]') || (modalOpen() ? null : document.querySelector('#bar [data-opt="' + id + '"]'));

/* The mic button sits in the header; this holds what voice has to say on the page. */
function voiceBox() {
  return h('div', { class: 'voice' },
    h('p', { class: 'hint', id: 'vnote', hidden: !mic }, t('v_note')),
    h('p', { id: 'vmsg', class: 'vmsg', role: 'status' }, mic ? t('v_listening') : ''),
    h('div', { id: 'vpick' }));
}
function paintMic() {
  const b = document.getElementById('mic');
  if (!b) return;
  b.textContent = t(mic ? 'v_stop' : 'v_start');
  b.setAttribute('aria-pressed', mic ? 'true' : 'false');
  const n = document.getElementById('vnote');
  if (n) n.hidden = !mic;
}
function voiceMsg(text, urgent) {
  const el = document.getElementById(modalOpen() ? 'mmsg' : 'vmsg');
  if (!el) return;
  el.className = urgent ? 'vmsg alert' : 'vmsg';
  el.textContent = text;
}
function toggleMic() {
  if (mic) { micOff(); voiceMsg(''); }
  else { mic = true; paintMic(); voiceMsg(t('v_listening')); listen(); }
  bump();
}
function micOff() {
  mic = false;
  clearSuggestion();
  pauseRec();
  stopSpeaking();
  paintMic();
}
function setHearing(on) {
  clearTimeout(hearTimer);
  hearing = on;
  if (on) hearTimer = setTimeout(() => setHearing(false), 15000); // a noisy room must not hold the screen open
  syncIdle();
}
function pauseRec() {
  const r = rec;
  rec = null;
  if (r) try { r.abort(); } catch (_) { /* already stopped */ }
  setHearing(false);
}
function listen() {
  if (!mic || speaking || rec || !micHere()) return;
  const r = new SR();
  r.lang = REC_LANG[S.lang];
  r.continuous = false;
  r.interimResults = false;
  r.maxAlternatives = 1;
  r.onspeechstart = () => { if (rec === r) setHearing(true); };
  r.onspeechend = () => { if (rec === r) setHearing(false); };
  r.onresult = ev => {
    if (rec !== r) return;
    const last = ev.results[ev.results.length - 1];
    if (last.isFinal !== false) heard(last[0].transcript);
  };
  r.onerror = ev => {
    if (rec !== r || ev.error === 'no-speech' || ev.error === 'aborted') return;
    micOff();
    voiceMsg(t(ev.error === 'network' ? 'v_offline' : 'v_blocked'));
  };
  r.onend = () => {
    if (rec !== r) return;
    rec = null;
    setHearing(false);
    setTimeout(listen, 300);
  };
  rec = r;
  try { r.start(); } catch (_) { micOff(); voiceMsg(t('v_blocked')); }
}

/* Reading aloud, only in a voice for the language: never Malay or Tamil in an English voice. Without one the text on
   screen is all there is. "No sound" silences the page, except replies to the microphone the patient switched on.
   The mic waits meanwhile, and the idle countdown stands still while it speaks. Returns whether it is speaking. */
const AGAIN_MS = 2000; // ASSUMPTION: the pause before Kenya asks again; to test with older volunteers
function speak(text, holds = true, onWord, again, parts) {
  if (snd === 'off' && !mic) return false;
  const tts = window.speechSynthesis, voice = voiceFor(S.lang);
  const list = (parts || [{ text, from: 0 }]).map(p => ({ text: p.text, from: p.from, url: clipFor(p.text) }));
  const natural = list.length > 0 && list.every(p => p.url);
  if (!natural && !voice) return false;
  stopSpeaking();
  const mine = ++utterance;
  speaking = true;
  speechHolds = holds;
  pauseRec();
  syncIdle();
  const over = () => { if (mine === utterance) { stopSpeaking(); listen(); } };
  const say = (words, base, next) => {
    const u = new SpeechSynthesisUtterance(words);
    u.voice = voice; u.lang = voice.lang;
    u.rate = 0.9; // ASSUMPTION: a little slower than the voice's own pace; to test with older volunteers
    u.pitch = 1.1; // a touch lighter, for a small bird; more would cost clarity for ears that lose high notes first
    if (onWord) u.onboundary = ev => { if (mine === utterance && ev.name === 'word') onWord(base + ev.charIndex, ev.charLength); };
    u.onend = next || over; u.onerror = over; // "not-allowed" before the first tap lands here too, and skips the repeat
    tts.speak(u);
  };
  const play = (items, next) => { // the clips one after another; the line being said is marked whole
    const one = k => {
      if (mine !== utterance) return;
      if (k >= items.length) return (next || over)();
      if (onWord) onWord(items[k].from, items[k].text.length);
      const a = clip = new Audio(items[k].url);
      a.onended = () => one(k + 1);
      a.onerror = over;
      a.play().catch(over); // refused before the first tap, like speech
    };
    one(0);
  };
  const first = next => natural ? play(list, next) : say(text, 0, next);
  const repeat = () => natural ? play([{ text: again.text, from: again.from, url: clipFor(again.text) }]) : say(again.text, again.from);
  // some browsers never report the end, or never start
  speakTimer = setTimeout(over, 4000 + (text.length + (again ? again.text.length : 0)) * 160 + (again ? AGAIN_MS : 0));
  first(again && (() => {
    if (mine !== utterance) return;
    if (onWord) onWord(-1, 0); // nothing marked during the pause
    setTimeout(() => { if (mine === utterance) repeat(); }, AGAIN_MS);
  }));
  return true;
}
function stopSpeaking() {
  clearMarks();
  if (!speaking) return;
  utterance++;
  speaking = false;
  clearTimeout(speakTimer);
  if (clip) { clip.onended = clip.onerror = null; clip.pause(); clip = null; }
  if (window.speechSynthesis) window.speechSynthesis.cancel();
  syncIdle();
  setTimeout(listen, 300);
}
/* The screen's question, rows and options, as shown. */
function screenText() {
  const r = root(), parts = [];
  for (const el of r.querySelectorAll('h1, h2, .visit, .give, .kicker, .prep p, #md, .rows dt, .rows dd, .note:not(#reply), #reply p, .placard, [data-opt]')) {
    if (!el.disabled) parts.push((el.querySelector(':scope > .real') || el).textContent.replace(/[.\s]+$/, ''));
  }
  if (!modalOpen() && setStep) parts.push(r.querySelector('.num').value, t('v_say_number'));
  return parts.join('. ');
}

function screenId() {
  if (modalKind) return modalKind;
  const e = nav[nav.length - 1];
  if (e.n === 'reason') return S.draft.condition === 'EMPTY' ? 'reason_empty' : 'reason';
  if (e.n === 'loose') return S.needleOnly ? 'loose_only' : 'loose';
  return e.n;
}
async function heard(transcript) {
  const mine = sid, at = viewNo;
  if (S.sending || askingView === at || !String(transcript).trim()) return;
  if (screenId() === 'chat' && S.chat.busy) return; // a question is on its way
  askingView = at;
  const ctl = new AbortController();
  const timeout = setTimeout(() => ctl.abort(), 20000);
  let j = null;
  try {
    const r = await fetch('/api/match', { method: 'POST', headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ language: S.lang, screen: screenId(), transcript: String(transcript).slice(0, 1000), confirming: !!pending }), signal: ctl.signal });
    j = await r.json();
  } catch (_) { j = null; }
  clearTimeout(timeout);
  if (askingView === at) askingView = -1;
  if (mine !== sid || at !== viewNo || !mic || S.sending) return; // screen changed, voice off or submitting meanwhile
  const ok = !!j && j.ok === true;
  if (screenId() === 'chat' && (!ok || j.kind === 'question')) return dictate(transcript, ok);
  act(ok ? j : { kind: 'none' });
}
/* Chat screen: what was heard goes into the question box. Without a word from the server it waits there for Send. */
function dictate(transcript, send) {
  if (S.chat.typed && S.chat.q.trim()) return; // never overwrite what the patient is typing
  if (!S.chat.spoke) { S.chat.spoke = true; bump(); } // only the first restarts the countdown: room noise must not hold the screen open
  S.chat.q = String(transcript).replace(/\p{Cf}/gu, '').replace(/[\s\p{Cc}]+/gu, ' ').trim().slice(0, 200); // cleaned as SpeechMatcher does
  if (send) return sendQuestion();
  document.getElementById('q').value = S.chat.q;
  voiceMsg(t('err_see'));
}
function clearSuggestion() {
  pending = null;
  for (const el of document.querySelectorAll('.suggest')) el.classList.remove('suggest');
  const box = document.getElementById('vpick');
  if (box) box.replaceChildren();
}
const optLabel = id => /^n\d+$/.test(id) ? id.slice(1) : (optButton(id) || {}).textContent;
function act(j) {
  const had = pending;
  if (j.kind === 'urgent') { clearSuggestion(); bump(); voiceMsg(j.text, true); window.scrollTo(0, 0); return speak(j.text); }
  if (j.kind === 'one_step') { voiceMsg(t('v_one')); return speak(t('v_one')); }
  if (j.kind === 'confirm' && had) { clearSuggestion(); bump(); return apply(had); }
  if (j.kind === 'dismiss') { clearSuggestion(); bump(); voiceMsg(''); return speak(screenText()); }
  if (j.kind === 'tap') { clearSuggestion(); bump(); return pointAt(j.id); }
  if (j.kind === 'match') { clearSuggestion(); bump(); voiceMsg(t('v_listening')); return apply(j.id); }
  if (j.kind === 'suggest') return suggest(j.id);
  notUnderstood();
}
/* Changes nothing. Read out once per screen only: background noise must not make the page talk on and on. */
function notUnderstood() {
  voiceMsg(t('v_none'));
  if (rereadView === viewNo) return;
  rereadView = viewNo;
  speak(t('v_none') + ' ' + screenText(), false);
}
function apply(id) {
  if (TAP_ONLY.includes(id)) return pointAt(id);
  if (id === 'repeat') { voiceMsg(''); return speak(screenText()); }
  if (id === 'back') return back();
  const num = /^n(\d+)$/.exec(id);
  if (num) {
    if (!setStep) return notUnderstood();
    setStep(+num[1]);
    return voiceMsg(t('v_set', { n: num[1] }));
  }
  const b = optButton(id);
  if (b && !b.disabled) b.click();
  else notUnderstood();
}
/* A tap-only action: ask for the tap. "Start over" opens its question first; nothing is ever pressed here. */
function pointAt(id) {
  if (id === 'start_over' && !modalKind && !['success', 'fail'].includes(nav[nav.length - 1].n)) askHome();
  const b = optButton(id === 'start_over' && modalKind === 'confirm' ? 'confirm_yes' : id);
  if (!b) return;
  const text = t('v_tap', { x: b.textContent });
  b.classList.add('suggest'); // highlight only: keyboard focus stays put, so Enter cannot confirm by accident
  b.scrollIntoView({ block: 'center' });
  voiceMsg(text);
  speak(text);
}
/* The AI's guess: shown and highlighted, applied only after a tap or "yes". */
function suggest(id) {
  clearSuggestion();
  const label = optLabel(id), box = document.getElementById('vpick');
  if (TAP_ONLY.includes(id) || !label || !box) { voiceMsg(t('v_none')); return; }
  pending = id;
  const b = optButton(id);
  if (b) b.classList.add('suggest');
  box.replaceChildren(h('button', { type: 'button', class: 'btn primary suggest', onclick: () => { clearSuggestion(); voiceMsg(''); apply(id); } }, label));
  const text = t('v_mean', { x: label });
  voiceMsg(text);
  window.scrollTo(0, 0);
  speak(text);
}
window.addEventListener('pagehide', micOff);
if (window.speechSynthesis) window.speechSynthesis.getVoices(); // some browsers load the list only when first asked

/* ---------- submit ---------- */
const say = msg => { document.getElementById('live').textContent = msg; };
const pick = f => Math.max(0, S.groups.findIndex(f));

/* While a submit is in flight nothing else on the page may navigate. */
function setBusy(on) { if (on) clearSuggestion(); for (const id of ['app', 'bar']) document.getElementById(id).inert = on; }
async function submitVisit() {
  if (S.sending) return;
  const mine = sid;
  S.sending = true; setBusy(true);
  const btn = document.getElementById('submit');
  btn.disabled = true; btn.setAttribute('aria-busy', 'true'); btn.textContent = t('sending'); say(t('sending'));
  const body = {
    language: S.lang, looseNeedles: S.looseNeedles || 0, needleOnly: S.needleOnly,
    groups: S.needleOnly ? [] : S.groups.map(g => ({ needle: g.needle, penCount: g.penCount, condition: g.condition, expiryMonth: g.expiryMonth, reason: g.reason }))
  };
  const ctl = new AbortController();
  const timeout = setTimeout(() => ctl.abort(), 15000);
  let status = 0, j = null;
  try {
    const r = await fetch('/api/visits', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body), signal: ctl.signal });
    status = r.status;
    try { j = await r.json(); } catch (_) { j = null; }
  } catch (_) { status = 0; j = null; }
  clearTimeout(timeout);
  if (mine !== sid) return; // the page was reset while sending
  S.sending = false; setBusy(false);
  if (status === 200 && j && j.ok === true && typeof j.visitNo === 'string') { S.visitNo = j.visitNo; nav = [{ n: 'success' }]; return show(); }
  const code = j && j.error;
  if (!j || !['validation', 'expiry_not_expired', 'expired_empty'].includes(code)) { nav.push({ n: 'fail' }); return show(); }
  S.draftGi = null; S.toSummary = true;
  if (code === 'expiry_not_expired') {
    S.err = t('err_expiry');
    return go('year', Number.isInteger(j.group) ? j.group : pick(g => g.reason === 'EXPIRED' && /^\d{4}-/.test(g.expiryMonth)));
  }
  if (code === 'expired_empty') {
    S.err = t('err_empty');
    return go('reason', Number.isInteger(j.group) ? j.group : pick(g => g.reason === 'EXPIRED' && g.condition === 'EMPTY'));
  }
  S.toSummary = false; S.err = t('err_generic'); show();
}

/* ---------- boot ---------- */
new ResizeObserver(() => document.documentElement.style.setProperty('--bar-h', document.getElementById('bar').offsetHeight + 'px')).observe(document.getElementById('bar'));
fresh('en');
show();
fetch('/api/state').then(r => r.json()).then(j => {
  if (j && j.ok && Array.isArray(j.languages)) {
    const l = j.languages.filter(x => LANGS.includes(x));
    if (l.length) allowed = l;
    if (!allowed.includes(S.lang)) S.lang = allowed[0];
    if (Array.isArray(j.chatLanguages)) chatLangs = j.chatLanguages;
    if (Array.isArray(j.micLanguages)) micLangs = j.micLanguages;
    if (j.motion === false) still0 = still = true; else motionOK = true;
    if (nav.length === 1 && nav[0].n === 'start') show();
  }
}).catch(() => {});
