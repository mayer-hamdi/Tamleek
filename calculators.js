/* Meyer Life — الحاسبات والمقيّم (وحدة مستقلة، بدون أي مكتبات)
   الاستخدام: MeyerCalculators.mount(document.getElementById('calc-mount'))
   الهوية: أسود #070B0E / كروت #111820 / بيبي بلو #8EB4F0 / Cairo / عربي RTL.
   المعادلات النقية في MeyerCalculators.formulas وقابلة للاختبار في Node. */
(function (global) {
  'use strict';

  /* ---------- أدوات أرقام ---------- */
  // يقبل أرقام عربية (٠١٢٣) وفواصل آلاف وعلامة ٪
  function parseNumber(v) {
    if (typeof v === 'number') return v;
    if (v == null) return NaN;
    var s = String(v)
      .replace(/[٠-٩]/g, function (d) { return '٠١٢٣٤٥٦٧٨٩'.indexOf(d); })
      .replace(/[۰-۹]/g, function (d) { return '۰۱۲۳۴۵۶۷۸۹'.indexOf(d); })
      .replace(/[٬,\s_]/g, '')
      .replace(/٫/g, '.')
      .replace(/[%٪]/g, '');
    return s === '' || s === '-' ? NaN : Number(s);
  }
  function parseCashflows(str) {
    if (Array.isArray(str)) return str.map(parseNumber);
    return String(str || '').split(/[,،;\n]+/).map(function (x) { return parseNumber(x.trim()); })
      .filter(function (x) { return isFinite(x); });
  }
  function need(cond, msg) { if (!cond) throw new RangeError(msg); }
  function pos(v, name) { need(isFinite(v) && v > 0, name + ' لازم يكون أكبر من صفر'); return v; }
  function nonNeg(v, name) { need(isFinite(v) && v >= 0, name + ' ما ينفعش يكون سالب'); return v; }
  function pct(v, name) { need(isFinite(v) && v >= 0 && v <= 100, name + ' لازم بين 0 و100٪'); return v / 100; }

  /* ---------- 1) سعر المتر ---------- */
  function pricePerM2(price, area) { return pos(price, 'السعر') / pos(area, 'المساحة'); }

  /* ---------- 2) صافي الدخل التشغيلي NOI ---------- */
  // NOI = (إيجار شهري × 12 + دخل آخر) × (1 − نسبة الشاغر) − مصاريف سنوية
  function noi(o) {
    o = o || {};
    var gross = nonNeg(o.monthlyRent || 0, 'الإيجار الشهري') * 12 + nonNeg(o.otherIncome || 0, 'الدخل الآخر');
    var vacancyLoss = gross * pct(o.vacancyPct || 0, 'نسبة الشاغر');
    var expenses = nonNeg(o.annualExpenses || 0, 'المصاريف السنوية');
    return { grossPotential: gross, vacancyLoss: vacancyLoss, effectiveIncome: gross - vacancyLoss,
             expenses: expenses, noi: gross - vacancyLoss - expenses };
  }

  /* ---------- 3) العائد الإجمالي والصافي ---------- */
  function grossYield(annualRent, price) { return nonNeg(annualRent, 'الإيجار السنوي') / pos(price, 'السعر'); }
  function netYield(noiValue, price) { need(isFinite(noiValue), 'NOI غير صالح'); return noiValue / pos(price, 'السعر'); }

  /* ---------- 4) معدل الرسملة Cap Rate + القيمة المستنتجة ---------- */
  function capRate(noiValue, price) { return netYield(noiValue, price); }
  function valueFromCap(noiValue, capRatePct) {
    need(isFinite(noiValue), 'NOI غير صالح');
    return noiValue / pos(capRatePct, 'معدل الرسملة') * 100;
  }

  /* ---------- 5) العائد على الكاش / حقوق الملكية / الأصول ---------- */
  // CoC = التدفق بعد خدمة الدين ÷ الكاش المدفوع
  // ROE = (التدفق + أصل القرض المسدد + زيادة قيمة الوحدة) ÷ الكاش المدفوع
  // ROA = (NOI + زيادة القيمة) ÷ سعر الوحدة
  function cashOnCash(o) {
    o = o || {};
    var cf = (o.noi || 0) - (o.annualDebtService || 0);
    var cash = pos(o.cashInvested, 'الكاش المدفوع');
    var out = { annualCashFlow: cf, cashOnCash: cf / cash,
      roe: (cf + (o.principalPaid || 0) + (o.appreciation || 0)) / cash, roa: null };
    if (o.price > 0) out.roa = ((o.noi || 0) + (o.appreciation || 0)) / o.price;
    return out;
  }

  /* ---------- 6) فترة الاسترداد (بسيطة ومخصومة) ---------- */
  function payback(investment, annualCashFlow) {
    pos(investment, 'الاستثمار');
    need(isFinite(annualCashFlow) && annualCashFlow > 0, 'التدفق السنوي لازم يكون موجب عشان فيه استرداد');
    return investment / annualCashFlow;
  }
  function discountedPayback(investment, annualCashFlow, discountPct, maxYears) {
    pos(investment, 'الاستثمار'); pos(annualCashFlow, 'التدفق السنوي');
    var r = (discountPct || 0) / 100, limit = maxYears || 60, cum = 0;
    for (var t = 1; t <= limit; t++) {
      var pv = annualCashFlow / Math.pow(1 + r, t);
      if (cum + pv >= investment) return (t - 1) + (investment - cum) / pv;
      cum += pv;
    }
    return null; // ما بيستردش خلال المدة
  }

  /* ---------- 7) نسبة تغطية خدمة الدين DSCR ---------- */
  function dscr(noiValue, annualDebtService) {
    need(isFinite(noiValue), 'NOI غير صالح');
    return noiValue / pos(annualDebtService, 'خدمة الدين السنوية');
  }
  function requiredNoiForDscr(targetDscr, annualDebtService) {
    return pos(targetDscr, 'DSCR المستهدف') * pos(annualDebtService, 'خدمة الدين السنوية');
  }

  /* ---------- 8) القيمة الحالية NPV / PV / FV ---------- */
  // cashflows[0] عند الزمن صفر، والباقي نهاية كل سنة
  function npv(ratePct, cashflows) {
    var r = (ratePct || 0) / 100, flows = parseCashflows(cashflows);
    need(flows.length > 0, 'اكتب تدفقات نقدية');
    need(r > -1, 'معدل الخصم لازم يكون أكبر من ‎-100٪');
    return flows.reduce(function (s, cf, t) { return s + cf / Math.pow(1 + r, t); }, 0);
  }
  function presentValue(futureValue, ratePct, years) {
    return futureValue / Math.pow(1 + (ratePct || 0) / 100, nonNeg(years, 'عدد السنين'));
  }
  function futureValue(present, ratePct, years) {
    return present * Math.pow(1 + (ratePct || 0) / 100, nonNeg(years, 'عدد السنين'));
  }
  function buildFlows(initial, annualCashFlow, years, exitValue) {
    var flows = [-Math.abs(initial || 0)], n = Math.round(pos(years, 'عدد السنين'));
    for (var t = 1; t <= n; t++) flows.push((annualCashFlow || 0) + (t === n ? (exitValue || 0) : 0));
    return flows;
  }

  /* ---------- 9) معدل العائد الداخلي IRR (تنصيف آمن) ---------- */
  function irr(cashflows) {
    var flows = parseCashflows(cashflows);
    need(flows.length >= 2, 'IRR محتاج تدفقين على الأقل');
    need(flows.some(function (x) { return x < 0; }) && flows.some(function (x) { return x > 0; }),
      'IRR محتاج تدفق سالب وتدفق موجب');
    function f(r) { return flows.reduce(function (s, cf, t) { return s + cf / Math.pow(1 + r, t); }, 0); }
    var lo = -0.9999, hi = 1, flo = f(lo), fhi = f(hi), guard = 0;
    while (flo * fhi > 0 && guard++ < 80) { hi = hi * 2 + 1; fhi = f(hi); }
    need(flo * fhi <= 0, 'مش لاقي IRR للتدفقات دي');
    for (var i = 0; i < 200; i++) {
      var mid = (lo + hi) / 2, fm = f(mid);
      if (Math.abs(fm) < 1e-10 || hi - lo < 1e-12) return mid;
      if (flo * fm <= 0) { hi = mid; fhi = fm; } else { lo = mid; flo = fm; }
    }
    return (lo + hi) / 2;
  }

  /* ---------- 10) التكلفة الحقيقية للتقسيط ---------- */
  // القسط في نهاية كل فترة. المعدل الضمني: القيمة الحالية للأقساط = السعر الكاش − المقدم
  function annuityPv(payment, ratePerPeriod, count) {
    if (Math.abs(ratePerPeriod) < 1e-12) return payment * count;
    return payment * (1 - Math.pow(1 + ratePerPeriod, -count)) / ratePerPeriod;
  }
  function impliedPeriodicRate(financed, payment, count) {
    pos(financed, 'المبلغ المموّل'); pos(payment, 'القسط'); pos(count, 'عدد الأقساط');
    if (payment * count <= financed) return payment * count === financed ? 0 : null; // تقسيط أرخص من الكاش
    var lo = 0, hi = 1;
    while (annuityPv(payment, hi, count) > financed && hi < 1e6) hi *= 2;
    for (var i = 0; i < 200; i++) {
      var mid = (lo + hi) / 2;
      if (annuityPv(payment, mid, count) > financed) lo = mid; else hi = mid;
    }
    return (lo + hi) / 2;
  }
  function trueInstallmentCost(o) {
    o = o || {};
    var cash = pos(o.cashPrice, 'سعر الكاش'), down = nonNeg(o.downPayment || 0, 'المقدم');
    var pmt = pos(o.installment, 'القسط'), count = Math.round(pos(o.count, 'عدد الأقساط'));
    var freq = pos(o.freqPerYear || 4, 'عدد الأقساط في السنة');
    var fees = nonNeg(o.extraFees || 0, 'مصاريف إضافية');
    need(down < cash, 'المقدم لازم يكون أقل من سعر الكاش');
    var financed = cash - down, totalInstallments = pmt * count;
    var totalPaid = down + totalInstallments + fees;
    var r = impliedPeriodicRate(financed, pmt, count);
    var pv = null;
    if (isFinite(o.discountPct)) {
      var rp = Math.pow(1 + o.discountPct / 100, 1 / freq) - 1;
      pv = down + fees + annuityPv(pmt, rp, count);
    }
    return { financed: financed, totalInstallments: totalInstallments, totalPaid: totalPaid,
      extraVsCash: totalPaid - cash, extraPct: (totalPaid - cash) / cash,
      years: count / freq, periodicRate: r,
      nominalAnnualRate: r == null ? null : r * freq,
      effectiveAnnualRate: r == null ? null : Math.pow(1 + r, freq) - 1,
      presentValueAtDiscount: pv };
  }

  /* ---------- 11) التمويل العقاري Mortgage ---------- */
  function mortgage(o) {
    o = o || {};
    var principal = o.principal > 0 ? o.principal
      : pos(o.price, 'سعر الوحدة') * (1 - pct(o.downPct || 0, 'نسبة المقدم'));
    var years = pos(o.years, 'مدة التمويل'), freq = o.paymentsPerYear || 12;
    var r = (o.annualRatePct || 0) / 100 / freq, n = Math.round(years * freq);
    need(r >= 0, 'الفايدة ما تنفعش تكون سالبة');
    var payment = r === 0 ? principal / n : principal * r / (1 - Math.pow(1 + r, -n));
    var balance = principal, interestPaid = 0, principalPaid = 0;
    var afterPeriods = Math.min(n, Math.round(nonNeg(o.balanceAfterYears || 0, 'بعد كام سنة') * freq));
    for (var i = 0; i < afterPeriods; i++) {
      var interest = balance * r, princ = payment - interest;
      balance -= princ; interestPaid += interest; principalPaid += princ;
    }
    return { principal: principal, downPayment: o.price > 0 ? o.price - principal : null,
      payment: payment, paymentsCount: n, totalPaid: r === 0 ? principal : payment * n,
      totalInterest: r === 0 ? 0 : payment * n - principal,
      balanceAfter: Math.max(0, balance), principalPaidAfter: principalPaid,
      interestPaidAfter: interestPaid };
  }

  /* ---------- 12) مقارنة بالسوق ---------- */
  function marketComparison(o) {
    o = o || {};
    var price = pos(o.price, 'السعر'), area = pos(o.area, 'المساحة');
    var marketPpm = pos(o.marketPricePerM2, 'سعر متر السوق');
    var unitPpm = price / area, fairValue = marketPpm * area;
    var out = { unitPricePerM2: unitPpm, marketPricePerM2: marketPpm, fairValue: fairValue,
      diffEgp: price - fairValue, diffPct: (unitPpm - marketPpm) / marketPpm,
      rentDiffPct: null, unitGrossYield: null, marketGrossYield: null };
    if (o.monthlyRent > 0) out.unitGrossYield = o.monthlyRent * 12 / price;
    if (o.marketMonthlyRent > 0) {
      out.marketGrossYield = o.marketMonthlyRent * 12 / fairValue;
      if (o.monthlyRent > 0) out.rentDiffPct = (o.monthlyRent - o.marketMonthlyRent) / o.marketMonthlyRent;
    }
    return out;
  }

  /* ---------- مقيّم الوحدة الكامل ---------- */
  function evaluateUnit(o) {
    o = o || {};
    var price = pos(o.price, 'سعر الوحدة'), area = pos(o.area, 'المساحة');
    var n = noi(o), debt = nonNeg(o.annualDebtService || 0, 'خدمة الدين السنوية');
    var cash = nonNeg(o.cashInvested || 0, 'الكاش المدفوع');
    var hold = Math.round(pos(o.holdYears || 5, 'مدة الاحتفاظ'));
    var rentGrowth = (o.rentGrowthPct || 0) / 100, apprec = (o.appreciationPct || 0) / 100;
    var exitGross = price * Math.pow(1 + apprec, hold);
    var exitNet = exitGross * (1 - pct(o.sellingCostPct || 0, 'مصاريف البيع')) - (o.remainingLoan || 0);
    var flows = [-cash];
    for (var t = 1; t <= hold; t++) {
      // NOI بيكبر بنمو الإيجار (المصاريف ثابتة كنسبة من الدخل الفعلي — تقريب معلن)
      var noiT = n.noi * Math.pow(1 + rentGrowth, t - 1);
      flows.push(noiT - debt + (t === hold ? exitNet : 0));
    }
    var market = o.marketPricePerM2 > 0
      ? marketComparison({ price: price, area: area, marketPricePerM2: o.marketPricePerM2,
          monthlyRent: o.monthlyRent, marketMonthlyRent: o.marketMonthlyRent }) : null;
    var cf = n.noi - debt;
    var res = {
      pricePerM2: price / area, noi: n, grossYield: grossYield((o.monthlyRent || 0) * 12, price),
      netYield: n.noi / price, capRate: n.noi / price, annualCashFlow: cf,
      cashOnCash: cash > 0 ? cf / cash : null,
      dscr: debt > 0 ? n.noi / debt : null,
      paybackOnPrice: n.noi > 0 ? price / n.noi : null,
      paybackOnCash: cash > 0 && cf > 0 ? cash / cf : null,
      market: market, exitGross: exitGross, exitNet: exitNet, leveredFlows: flows,
      irr: null, npv: null
    };
    if (cash > 0) {
      try { res.irr = irr(flows); } catch (e) { res.irr = null; }
      res.npv = npv(o.discountPct || 0, flows);
    }
    res.score = scoreUnit(res);
    return res;
  }
  // مؤشر استرشادي شفاف (مش توصية شراء): 100 نقطة موزعة على 5 بنود
  function scoreUnit(r) {
    var parts = [];
    function band(v, bands, max) {
      if (v == null || !isFinite(v)) return 0;
      for (var i = 0; i < bands.length; i++) if (v >= bands[i][0]) return bands[i][1];
      return 0;
    }
    parts.push({ label: 'Cap Rate', points: band(r.capRate, [[0.08, 25], [0.06, 18], [0.045, 12], [0.03, 6]]), max: 25 });
    parts.push({ label: 'العائد على الكاش', points: band(r.cashOnCash, [[0.12, 20], [0.08, 15], [0.05, 9], [0, 4]]), max: 20 });
    parts.push({ label: 'تغطية الدين DSCR', max: 15,
      points: r.dscr == null ? 15 : band(r.dscr, [[1.4, 15], [1.25, 12], [1.1, 8], [1, 4]]) });
    var disc = r.market ? -r.market.diffPct : null;
    parts.push({ label: 'السعر مقابل السوق', max: 20,
      points: disc == null ? 0 : band(disc, [[0.10, 20], [0, 15], [-0.10, 8]]) });
    var pb = r.paybackOnCash;
    parts.push({ label: 'استرداد الكاش', max: 20,
      points: pb == null ? 0 : (pb <= 8 ? 20 : pb <= 12 ? 14 : pb <= 18 ? 8 : 3) });
    return { total: parts.reduce(function (s, p) { return s + p.points; }, 0), parts: parts };
  }

  var formulas = { parseNumber: parseNumber, parseCashflows: parseCashflows,
    pricePerM2: pricePerM2, noi: noi, grossYield: grossYield, netYield: netYield,
    capRate: capRate, valueFromCap: valueFromCap, cashOnCash: cashOnCash,
    payback: payback, discountedPayback: discountedPayback, dscr: dscr,
    requiredNoiForDscr: requiredNoiForDscr, npv: npv, presentValue: presentValue,
    futureValue: futureValue, buildFlows: buildFlows, irr: irr,
    trueInstallmentCost: trueInstallmentCost, mortgage: mortgage,
    marketComparison: marketComparison, evaluateUnit: evaluateUnit, scoreUnit: scoreUnit };

  /* ---------- تنسيق ---------- */
  function fmtMoney(v) {
    if (v == null || !isFinite(v)) return '—';
    return Math.round(v).toLocaleString('en-US') + ' جنيه';
  }
  function fmtPct(decimal, digits) {
    if (decimal == null || !isFinite(decimal)) return '—';
    return (decimal * 100).toFixed(digits == null ? 2 : digits) + '%';
  }
  function fmtNum(v, digits) {
    if (v == null || !isFinite(v)) return '—';
    return Number(v).toLocaleString('en-US', { minimumFractionDigits: digits || 0, maximumFractionDigits: digits || 0 });
  }
  function fmtYears(v) { return v == null || !isFinite(v) ? '—' : v.toFixed(1) + ' سنة'; }

  /* ---------- تعريف الحاسبات (حقول + حساب + شرح) ---------- */
  function F(key, label, def, opts) {
    var f = { key: key, label: label, def: def }; if (opts) for (var k in opts) f[k] = opts[k]; return f;
  }
  var CALCS = [
    { id: 'evaluator', title: 'المقيّم', icon: '◎',
      desc: 'القيم دي أمثلة من الدليل، بدّلها بأرقام الوحدة الحقيقية.',
      fields: [
        F('desc', '1 · بيانات الوحدة — وصف الوحدة', 'وحدة مكتبية، الدور الثالث (مثال)', { type: 'text', wide: true }),
        F('netArea', 'المساحة الصافية (م²)', 60, { hint: 'المساحة المستخدمة جوه الوحدة' }),
        F('grossArea', 'المساحة الإجمالية / البنائية (م²)', 70, { hint: 'المساحة اللي المطوّر بيسعّرها' }),
        F('price', 'السعر الإجمالي (ج.م)', 4200000, { hint: 'إجمالي كل الدفعات بالاسمي' }),
        F('monthlyRent', 'الإيجار المتوقع (ج.م / شهر)', 28000, { hint: 'استخدم إيجارات مستأجرين حقيقيين جنبك بيدفعوها' }),
        F('vacancyPct', '2 · خطة السداد والسوق — الفراغ (% من السنة فاضي)', 10, { hint: 'مثال: 10% يعني حوالي 5 أسابيع في السنة' }),
        F('annualExpenses', 'تكاليف المالك في السنة (ج.م / سنة)', 60000, { hint: 'رسوم الخدمة والصيانة والضرائب والتأمين والإدارة' }),
        F('downPct', 'المقدم (% من السعر)', 10),
        F('installYears', 'مدة التقسيط (سنين)', 8, { hint: 'أقساط سنوية متساوية في آخر كل سنة (مبسطة)' }),
        F('discountPct', 'نسبة الخصم (سنوي %)', 20, { hint: 'اللي فلوسك تقدر تكسبه بأمان في مكان تاني، إنت اللي تختارها.' }),
        F('targetYieldPct', 'المستهدف / صافي العائد السوقي (%)', 9, { hint: 'صافي اللي وحدات مشابهة بتكسبه في المنطقة، من بحثك السوقي' }),
        F('comp1', 'مقارنة 1 (ج.م / متر صافي)', 38000),
        F('comp2', 'مقارنة 2 (ج.م / متر صافي)', 40000),
        F('comp3', 'مقارنة 3 (ج.م / متر صافي)', 36000) ],
      run: function (v) {
        var price = +v.price, net = +v.netArea, gross = +v.grossArea;
        var grossRent = (+v.monthlyRent) * 12;
        var afterVacancy = grossRent * (1 - (+v.vacancyPct) / 100);
        var noi = afterVacancy - (+v.annualExpenses);
        var down = price * (+v.downPct) / 100, years = Math.max(1, Math.round(+v.installYears));
        var annual = (price - down) / years, disc = (+v.discountPct) / 100;
        var pv = down; for (var t = 1; t <= years; t++) pv += annual / Math.pow(1 + disc, t);
        var comps = [+v.comp1, +v.comp2, +v.comp3].filter(function (x) { return x > 0; });
        var compAvg = comps.length ? comps.reduce(function (a, b) { return a + b; }, 0) / comps.length : 0;
        var pvPerM = pv / net, netYieldPv = noi / pv;
        var incomePerM = (+v.targetYieldPct) > 0 ? (noi / ((+v.targetYieldPct) / 100)) / net : 0;
        var prem = compAvg ? (pvPerM - compAvg) / compAvg : 0;
        var vsIncome = incomePerM ? (pvPerM - incomePerM) / incomePerM : 0;
        var rows = [
          ['3 · الحكم والنتائج — صافي العائد على القيمة الحالية', fmtPct(netYieldPv, 1), 1],
          ['سعر المتر (قيمة حالية)', fmtMoney(pvPerM) + ' / م²', 1],
          ['سعر المتر — صافي سعر المتر (اسمي)', fmtMoney(price / net) + ' / م²'],
          ['إجمالي سعر المتر (اسمي)', fmtMoney(price / gross) + ' / م²'],
          ['الكفاءة (صافي ÷ إجمالي)', fmtPct(net / gross, 1)],
          ['الإيجار والعائد — الإيجار السنوي الإجمالي', fmtMoney(grossRent)],
          ['الإيجار بعد الفراغ', fmtMoney(afterVacancy)],
          ['صافي دخل التشغيل (بعد الفراغ والتكاليف)', fmtMoney(noi), 1],
          ['العائد الإجمالي', fmtPct(grossRent / price, 1)],
          ['صافي العائد (على السعر الاسمي)', fmtPct(noi / price, 1)],
          ['مدة الاسترداد البسيطة', fmtYears(price / noi)],
          ['الأقساط والقيمة الحالية — القيمة الحالية لخطة السداد (السعر الحقيقي)', fmtMoney(pv), 1],
          ['الخطة بتقلل السعر الحقيقي بـ', fmtPct(1 - pv / price, 1)],
          ['صافي سعر المتر (قيمة حالية)', fmtMoney(pvPerM) + ' / م²'],
          ['صافي العائد (قيمة حالية)', fmtPct(netYieldPv, 1)],
          ['مقارنة بالسوق — متوسط المقارنات', fmtMoney(compAvg) + ' / م²'],
          ['علاوة (+) / خصم (-) عن المقارنات', fmtPct(prem, 1)],
          ['قيمة الدخل للمتر', fmtMoney(incomePerM) + ' / م²'],
          ['السعر (قيمة حالية) مقابل قيمة الدخل', fmtPct(vsIncome, 1)] ];
        var bullets = [
          'سعر المتر ' + (prem <= 0 ? 'أقل' : 'أعلى') + ' من المقارنات بـ' + fmtPct(Math.abs(prem), 1),
          noi > 0 ? 'الإيجار بيسند السعر' : 'الإيجار مش بيسند السعر بالافتراضات دي',
          'العائد ' + fmtPct(netYieldPv, 1) + (netYieldPv * 100 >= +v.targetYieldPct ? ' ≥ المستهدف ' : ' < المستهدف ') + fmtNum(+v.targetYieldPct, 1) + '%' ];
        return { rows: rows,
          verdict: 'الحكم: الأرقام ' + (netYieldPv * 100 >= +v.targetYieldPct && prem <= 0.05 ? 'متماسكة على الافتراضات دي.' : 'محتاجة مراجعة على الافتراضات دي.') + ' ' + bullets.join(' · '),
          note: 'قارن الوحدات بصافي سعر المتر على أساس القيمة الحالية، مش السعر المعلن. المهم هو صافي العائد، بعد الفراغ والتكاليف. القيمة الحالية هي السعر الحقيقي لخطة السداد. لو العلاوة كبيرة لازم يبقى فيه سبب ملموس: الموقع، الدور، الواجهة، تاريخ التسليم. موديل مبسط: بيتجاهل نمو الإيجار وقيمة إعادة البيع والضرائب فوق التكاليف اللي كتبتها والأقساط غير المتساوية.' };
      } },
    { id: 'price-m2', title: 'سعر المتر', icon: '▦', desc: 'سعر الوحدة ÷ المساحة، ومقارنته بسعر متر السوق.',
      fields: [F('price', 'سعر الوحدة (جنيه)', 5000000), F('area', 'المساحة (م²)', 150),
               F('marketPricePerM2', 'سعر متر السوق (اختياري)', 35000)],
      run: function (v) {
        var ppm = pricePerM2(v.price, v.area), rows = [['سعر المتر', fmtMoney(ppm) + '/م²', 1]];
        if (v.marketPricePerM2 > 0) {
          var m = marketComparison(v);
          rows.push(['القيمة بسعر السوق', fmtMoney(m.fairValue)],
                    ['الفرق عن السوق', fmtPct(m.diffPct) + ' (' + fmtMoney(m.diffEgp) + ')']);
        }
        return { rows: rows, note: 'قارن نفس نوع المساحة (بيعي/صافي) ونفس التشطيب، وإلا المقارنة مضللة.' };
      } },
    { id: 'yield', title: 'العائد الإجمالي والصافي', icon: '%', desc: 'الإجمالي قبل المصاريف، والصافي بعدها — الفرق بينهم هو الحقيقة.',
      fields: [F('price', 'سعر الوحدة (جنيه)', 5000000), F('monthlyRent', 'الإيجار الشهري', 30000),
               F('vacancyPct', 'نسبة الشاغر ٪', 5), F('annualExpenses', 'مصاريف سنوية', 36000)],
      run: function (v) {
        var n = noi(v);
        return { rows: [['الإيجار السنوي', fmtMoney(v.monthlyRent * 12)],
          ['العائد الإجمالي', fmtPct(grossYield(v.monthlyRent * 12, v.price)), 1],
          ['NOI بعد الشاغر والمصاريف', fmtMoney(n.noi)],
          ['العائد الصافي', fmtPct(netYield(n.noi, v.price)), 1]],
          note: 'العائد الصافي هنا هو نفسه Cap Rate لما يتحسب على سعر الشراء.' };
      } },
    { id: 'noi', title: 'صافي الدخل NOI', icon: '≡', desc: 'الدخل الفعلي بعد الشاغر ناقص مصاريف التشغيل (قبل خدمة الدين والضرايب الشخصية).',
      fields: [F('monthlyRent', 'الإيجار الشهري', 30000), F('otherIncome', 'دخل آخر سنوي (جراج/إعلان…)', 0),
               F('vacancyPct', 'نسبة الشاغر ٪', 5), F('annualExpenses', 'مصاريف سنوية (صيانة/إدارة/تأمين/ضريبة عقارية)', 36000)],
      run: function (v) {
        var n = noi(v);
        return { rows: [['الدخل الإجمالي المحتمل', fmtMoney(n.grossPotential)],
          ['خسارة الشاغر', fmtMoney(n.vacancyLoss)], ['الدخل الفعلي', fmtMoney(n.effectiveIncome)],
          ['المصاريف', fmtMoney(n.expenses)], ['NOI', fmtMoney(n.noi) + '/سنة', 1],
          ['NOI الشهري المكافئ', fmtMoney(n.noi / 12)]],
          note: 'NOI ما بيخصمش أقساط التمويل ولا الإهلاك — دول بييجوا بعده في التدفق النقدي.' };
      } },
    { id: 'cap', title: 'Cap Rate والقيمة', icon: '◈', desc: 'NOI ÷ السعر، والعكس: القيمة اللي السوق يدفعها عند معدل رسملة معين.',
      fields: [F('noiValue', 'NOI السنوي (جنيه)', 306000), F('price', 'سعر الوحدة (جنيه)', 5000000),
               F('targetCapPct', 'Cap Rate السوق للمقارنة ٪', 7)],
      run: function (v) {
        var cap = capRate(v.noiValue, v.price), val = valueFromCap(v.noiValue, v.targetCapPct);
        return { rows: [['Cap Rate للوحدة', fmtPct(cap), 1],
          ['القيمة عند Cap السوق ' + v.targetCapPct + '%', fmtMoney(val), 1],
          ['الفرق عن السعر المطلوب', fmtMoney(val - v.price)]],
          verdict: cap * 100 >= v.targetCapPct ? 'العائد أعلى من معدل السوق المدخل — السعر أقل من قيمة الدخل.'
            : 'العائد أقل من معدل السوق المدخل — السعر أعلى من قيمة الدخل.',
          note: 'كل ما Cap Rate يعلى، السعر اللي السوق يدفعه على نفس الدخل يقل.' };
      } },
    { id: 'coc', title: 'العائد على الكاش ROE/ROA', icon: '◉', desc: 'العائد على فلوسك إنت (CoC وROE) مقابل العائد على الأصل كله (ROA).',
      fields: [F('noiValue', 'NOI السنوي', 306000), F('annualDebtService', 'خدمة الدين السنوية', 180000),
               F('cashInvested', 'الكاش المدفوع (مقدم + مصاريف)', 1000000),
               F('principalPaid', 'أصل القرض المسدد في السنة', 60000),
               F('appreciation', 'زيادة قيمة الوحدة في السنة', 200000),
               F('price', 'سعر الوحدة', 5000000)],
      run: function (v) {
        var r = cashOnCash({ noi: v.noiValue, annualDebtService: v.annualDebtService,
          cashInvested: v.cashInvested, principalPaid: v.principalPaid,
          appreciation: v.appreciation, price: v.price });
        return { rows: [['التدفق النقدي السنوي', fmtMoney(r.annualCashFlow)],
          ['Cash-on-Cash', fmtPct(r.cashOnCash), 1], ['ROE على حقوق الملكية', fmtPct(r.roe), 1],
          ['ROA على الأصل', fmtPct(r.roa)]],
          note: 'ROE بيجمع التدفق + سداد الأصل + زيادة القيمة. زيادة القيمة تقديرية، ما تخلطهاش بالكاش.' };
      } },
    { id: 'payback', title: 'فترة الاسترداد', icon: '↩', desc: 'كام سنة عشان التدفق يرجّع الاستثمار — بسيطة ومخصومة بقيمة الفلوس في الزمن.',
      fields: [F('investment', 'الاستثمار (السعر أو الكاش المدفوع)', 5000000),
               F('annualCashFlow', 'التدفق السنوي الصافي', 306000), F('discountPct', 'معدل الخصم ٪', 15)],
      run: function (v) {
        var simple = payback(v.investment, v.annualCashFlow);
        var disc = discountedPayback(v.investment, v.annualCashFlow, v.discountPct);
        return { rows: [['الاسترداد البسيط', fmtYears(simple), 1],
          ['الاسترداد المخصوم عند ' + v.discountPct + '%', disc == null ? 'مش بيسترد خلال 60 سنة' : fmtYears(disc), 1],
          ['التدفق الشهري المكافئ', fmtMoney(v.annualCashFlow / 12)]],
          note: 'البسيط بيجاهل قيمة الفلوس في الزمن ونمو الإيجار وزيادة سعر الوحدة.' };
      } },
    { id: 'dscr', title: 'تغطية الدين DSCR', icon: '⚖', desc: 'NOI ÷ خدمة الدين. فوق 1.25 مريح عادةً للبنوك، وتحت 1.0 الإيجار ما بيغطيش القسط.',
      fields: [F('noiValue', 'NOI السنوي', 306000), F('annualDebtService', 'خدمة الدين السنوية (أصل + فايدة)', 240000),
               F('targetDscr', 'DSCR المستهدف', 1.25)],
      run: function (v) {
        var d = dscr(v.noiValue, v.annualDebtService);
        var req = requiredNoiForDscr(v.targetDscr, v.annualDebtService);
        return { rows: [['DSCR', fmtNum(d, 2) + 'x', 1],
          ['الفائض بعد خدمة الدين', fmtMoney(v.noiValue - v.annualDebtService)],
          ['NOI المطلوب عند ' + v.targetDscr + 'x', fmtMoney(req)],
          ['هامش الأمان', fmtPct(1 - 1 / d) + ' نزول في NOI قبل التعادل']],
          verdict: d >= 1.25 ? 'تغطية مريحة.' : d >= 1 ? 'بيغطي بالعافية — أي شاغر هيوجع.' : 'الإيجار ما بيغطيش القسط.',
          note: 'احسب NOI بعد الشاغر والمصاريف، مش الإيجار الإجمالي.' };
      } },
    { id: 'irr', title: 'IRR العائد الداخلي', icon: '↗', desc: 'العائد السنوي اللي بيحسب توقيت كل تدفق. سيب خانة التدفقات فاضية لاستخدام الحقول، أو اكتب تدفقاتك سنة بسنة.',
      fields: [F('initial', 'الاستثمار الأولي (كاش مدفوع)', 1000000),
               F('annualCashFlow', 'التدفق السنوي', 126000), F('years', 'عدد السنين', 5),
               F('exitValue', 'صافي قيمة الخروج في آخر سنة', 1800000),
               F('flowsText', 'أو تدفقات مخصصة (مفصولة بفواصل، الأول سالب)', '', { type: 'text', wide: true })],
      run: function (v) {
        var flows = v.flowsText && String(v.flowsText).trim()
          ? parseCashflows(v.flowsText) : buildFlows(v.initial, v.annualCashFlow, v.years, v.exitValue);
        var r = irr(flows);
        return { rows: [['IRR السنوي', fmtPct(r), 1],
          ['عدد التدفقات', String(flows.length)],
          ['مجموع التدفقات بدون خصم', fmtMoney(flows.reduce(function (s, x) { return s + x; }, 0))]],
          note: 'IRR حساس جداً لقيمة الخروج — جرّب خروج أقل وشوف الرقم بيتحرك قد إيه.' };
      } },
    { id: 'npv', title: 'NPV والقيمة الحالية', icon: 'PV', desc: 'قيمة التدفقات الجاية بفلوس النهاردة. NPV موجب عند معدل خصمك يعني الصفقة بتكسب فوق البديل.',
      fields: [F('discountPct', 'معدل الخصم ٪ (بديلك الآمن)', 15),
               F('initial', 'الاستثمار الأولي', 1000000), F('annualCashFlow', 'التدفق السنوي', 126000),
               F('years', 'عدد السنين', 5), F('exitValue', 'صافي قيمة الخروج', 1800000),
               F('futureAmount', 'مبلغ مستقبلي واحد لحساب PV', 1210000),
               F('futureYears', 'بعد كام سنة؟', 2),
               F('flowsText', 'أو تدفقات مخصصة (مفصولة بفواصل)', '', { type: 'text', wide: true })],
      run: function (v) {
        var flows = v.flowsText && String(v.flowsText).trim()
          ? parseCashflows(v.flowsText) : buildFlows(v.initial, v.annualCashFlow, v.years, v.exitValue);
        var value = npv(v.discountPct, flows);
        return { rows: [['NPV عند خصم ' + v.discountPct + '%', fmtMoney(value), 1],
          ['PV للمبلغ المستقبلي', fmtMoney(presentValue(v.futureAmount, v.discountPct, v.futureYears))],
          ['FV للاستثمار الأولي بنفس المعدل', fmtMoney(futureValue(v.initial, v.discountPct, v.years))]],
          verdict: value > 0 ? 'NPV موجب: بتكسب فوق معدل الخصم المدخل.' : 'NPV سالب: البديل عند معدل الخصم ده أحسن على الورق.',
          note: 'معدل الخصم هو عائد بديلك (شهادة/سند) أو تكلفة فلوسك — اختياره بيغيّر القرار.' };
      } },
    { id: 'installment', title: 'التكلفة الحقيقية للتقسيط', icon: '▤', desc: 'التقسيط مش ببلاش: إجمالي المدفوع، الزيادة عن الكاش، والفايدة الضمنية المخفية في الخطة.',
      fields: [F('cashPrice', 'سعر الكاش', 5000000), F('downPayment', 'المقدم', 500000),
               F('installment', 'قيمة القسط', 225000),
               F('count', 'عدد الأقساط', 32),
               F('freqPerYear', 'الأقساط في السنة', 4, { type: 'select',
                 options: [[12, 'شهري (12)'], [4, 'ربع سنوي (4)'], [2, 'نصف سنوي (2)'], [1, 'سنوي (1)']] }),
               F('extraFees', 'مصاريف إضافية مقدمة (صيانة/إدارية…)', 0),
               F('discountPct', 'معدل خصم لمقارنة PV ٪', 15)],
      run: function (v) {
        var r = trueInstallmentCost(v);
        return { rows: [['المبلغ المموّل (كاش − مقدم)', fmtMoney(r.financed)],
          ['إجمالي الأقساط', fmtMoney(r.totalInstallments)],
          ['إجمالي المدفوع كله', fmtMoney(r.totalPaid), 1],
          ['الزيادة عن سعر الكاش', fmtMoney(r.extraVsCash) + ' (' + fmtPct(r.extraPct) + ')', 1],
          ['مدة السداد', fmtYears(r.years)],
          ['الفايدة الضمنية الاسمية سنوياً', fmtPct(r.nominalAnnualRate)],
          ['الفايدة الضمنية الفعلية سنوياً', fmtPct(r.effectiveAnnualRate), 1],
          ['PV للخطة عند خصم ' + v.discountPct + '%', fmtMoney(r.presentValueAtDiscount)]],
          verdict: r.presentValueAtDiscount != null && r.presentValueAtDiscount < v.cashPrice
            ? 'بالقيمة الحالية التقسيط أرخص من الكاش عند معدل الخصم ده.'
            : 'بالقيمة الحالية الكاش أرخص عند معدل الخصم ده.',
          note: 'الأقساط محسوبة في نهاية كل فترة. وديعة الصيانة لو بتتدفع مع الأقساط ضيفها في المصاريف أو زوّد القسط.' };
      } },
    { id: 'mortgage', title: 'التمويل العقاري', icon: '⌂', desc: 'قسط التمويل البنكي وإجمالي الفايدة والمتبقي بعد مدة — بفايدة ثابتة وقسط ثابت.',
      fields: [F('price', 'سعر الوحدة', 5000000), F('downPct', 'نسبة المقدم ٪', 20),
               F('annualRatePct', 'الفايدة السنوية ٪', 18), F('years', 'مدة التمويل (سنين)', 15),
               F('balanceAfterYears', 'المتبقي بعد كام سنة؟', 5)],
      run: function (v) {
        var r = mortgage(v);
        return { rows: [['المقدم', fmtMoney(r.downPayment)], ['مبلغ التمويل', fmtMoney(r.principal)],
          ['القسط الشهري', fmtMoney(r.payment), 1], ['عدد الأقساط', String(r.paymentsCount)],
          ['إجمالي المدفوع للبنك', fmtMoney(r.totalPaid)],
          ['إجمالي الفايدة', fmtMoney(r.totalInterest), 1],
          ['المتبقي بعد ' + v.balanceAfterYears + ' سنة', fmtMoney(r.balanceAfter)],
          ['أصل مسدد لحد وقتها', fmtMoney(r.principalPaidAfter)]],
          note: 'تقدير بفايدة ثابتة من غير مصاريف بنكية أو تأمين أو تغيّر فايدة — الرقم النهائي من البنك.' };
      } },
    { id: 'market', title: 'مقارنة بالسوق', icon: '⇄', desc: 'الوحدة أغلى ولا أرخص من السوق؟ بسعر المتر والإيجار والعائد.',
      fields: [F('price', 'سعر الوحدة', 5000000), F('area', 'المساحة (م²)', 150),
               F('marketPricePerM2', 'سعر متر السوق', 35000),
               F('monthlyRent', 'إيجار الوحدة الشهري', 30000),
               F('marketMonthlyRent', 'إيجار السوق الشهري لوحدة مماثلة', 28000)],
      run: function (v) {
        var m = marketComparison(v);
        return { rows: [['سعر متر الوحدة', fmtMoney(m.unitPricePerM2) + '/م²'],
          ['سعر متر السوق', fmtMoney(m.marketPricePerM2) + '/م²'],
          ['الفرق', fmtPct(m.diffPct) + ' (' + fmtMoney(m.diffEgp) + ')', 1],
          ['القيمة العادلة بسعر السوق', fmtMoney(m.fairValue), 1],
          ['فرق الإيجار عن السوق', fmtPct(m.rentDiffPct)],
          ['العائد الإجمالي للوحدة', fmtPct(m.unitGrossYield)],
          ['العائد الإجمالي بسعر/إيجار السوق', fmtPct(m.marketGrossYield)]],
          verdict: m.diffPct < -0.02 ? 'تحت سعر السوق المدخل.' : m.diffPct > 0.02 ? 'فوق سعر السوق المدخل.' : 'قريب من سعر السوق المدخل.',
          note: 'سعر متر السوق وإيجاره من عندك إنت من مقارنات حقيقية — الحاسبة ما بتخترعش أرقام سوق.' };
      } }
  ];

  /* ---------- الواجهة ---------- */
  var CSS = [
    '.mcalc{line-height:1.65;overflow-wrap:break-word;direction:rtl;background:#070B0E;color:#F0F4F8;font-family:Cairo,system-ui,sans-serif}',
    '.mcalc *{box-sizing:border-box}',
    '.mcalc-head h2{margin:0 0 4px;font-size:19px;color:#8EB4F0}',
    '.mcalc-head p{margin:0;color:#9AAABB;font-size:13px;line-height:1.7}',
    '.mcalc-chips{display:flex;gap:8px;overflow-x:auto;padding:12px 0 4px;-webkit-overflow-scrolling:touch}',
    '.mcalc-chip{flex:0 0 auto;background:#111820;color:#F0F4F8;border:1px solid #1A2634;border-radius:14px;',
    'padding:9px 13px;font-family:inherit;font-weight:700;font-size:13px;white-space:nowrap;cursor:pointer}',
    '.mcalc-chip.on{border-color:#8EB4F0;color:#8EB4F0}',
    '.mcalc-chip .ic{color:#8EB4F0;margin-inline-end:5px}',
    '.mcalc-panel{background:#111820;border:1px solid #1A2634;border-radius:18px;padding:10px;margin:7px 0}',
    '.mcalc-panel h3{margin:0 0 4px;font-size:17px;color:#8EB4F0}',
    '.mcalc-desc{color:#9AAABB;font-size:13px;line-height:1.7;margin:0 0 10px}',
    '.mcalc-grid{display:grid;grid-template-columns:1fr 1fr;gap:4px 12px}',
    '@media(max-width:520px){.mcalc-grid{grid-template-columns:1fr}}',
    '.mcalc-field.wide{grid-column:1/-1}',
    '.mcalc-field label{display:block;color:#9AAABB;font-size:13px;font-weight:700;margin-top:8px}',
    '.mcalc-field input,.mcalc-field select{width:100%;background:#070B0E;color:#F0F4F8;',
    'border:1px solid #1A2634;border-radius:12px;padding:10px;font-family:inherit;font-size:15px;margin:5px 0 0}',
    '.mcalc-field input:focus,.mcalc-field select:focus{outline:none;border-color:#8EB4F0}',
    '.mcalc-out{margin-top:14px;border-top:1px solid #1A2634}',
    '.mcalc-row{display:flex;justify-content:space-between;gap:12px;padding:10px 0;',
    'border-bottom:1px solid #1A2634;align-items:center}',
    '.mcalc-row b{font-size:14px;font-weight:600;min-width:0;overflow-wrap:break-word;line-height:1.6}',
    '.mcalc-row .val{direction:ltr;unicode-bidi:isolate;text-align:left;font-weight:700;flex:0 0 auto}',
    '.mcalc-row.strong b{color:#8EB4F0}.mcalc-row.strong .val{color:#8EB4F0;font-size:16px}',
    '.mcalc-verdict{margin-top:12px;background:#0B1219;border:1px solid #8EB4F0;border-radius:14px;',
    'padding:9px 11px;font-weight:700;line-height:1.7}',
    '.mcalc-note{color:#9AAABB;font-size:12.5px;line-height:1.8;margin-top:10px}',
    '.mcalc-err{color:#F0F4F8;border:1px solid #8EB4F0;border-radius:14px;padding:9px 11px;margin-top:12px;line-height:1.7}',
    '.mcalc-actions{display:flex;gap:8px;margin-top:14px}',
    '.mcalc-btn{background:#8EB4F0;color:#070B0E;border:0;border-radius:12px;padding:11px 16px;',
    'font-family:inherit;font-weight:800;cursor:pointer}',
    '.mcalc-btn.ghost{background:#111820;color:#8EB4F0;border:1px solid #8EB4F0}'
  ].join('');

  function esc(s) {
    return String(s).replace(/[&<>"']/g, function (c) {
      return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c];
    });
  }

  function mount(el, opts) {
    if (!el) throw new Error('MeyerCalculators.mount: عنصر التركيب مش موجود');
    opts = opts || {};
    if (!document.getElementById('mcalc-style')) {
      var style = document.createElement('style');
      style.id = 'mcalc-style'; style.textContent = CSS;
      document.head.appendChild(style);
    }
    var storeKey = opts.storageKey || 'meyer_calc_v1';
    var saved = {};
    if (opts.persist !== false) {
      try { saved = JSON.parse(localStorage.getItem(storeKey) || '{}'); } catch (e) { saved = {}; }
    }
    var state = { active: saved.__active || 'evaluator', values: saved.values || {} };
    CALCS.forEach(function (c) {
      state.values[c.id] = state.values[c.id] || {};
      c.fields.forEach(function (f) {
        if (state.values[c.id][f.key] == null) state.values[c.id][f.key] = f.def;
      });
    });

    el.innerHTML =
      '<div class="mcalc" dir="rtl" lang="ar">' +
        '<div class="mcalc-head"><h2>الحاسبات والمقيّم</h2>' +
        '<p>' + CALCS.length + ' حاسبة + مقيّم وحدة كامل — النتيجة بتتحدث وانت بتكتب، وكل حاجة على الجهاز.</p></div>' +
        '<div class="mcalc-chips" role="tablist"></div><div class="mcalc-body"></div></div>';
    var chipsEl = el.querySelector('.mcalc-chips'), bodyEl = el.querySelector('.mcalc-body');

    function save() {
      if (opts.persist === false) return;
      try { localStorage.setItem(storeKey, JSON.stringify({ __active: state.active, values: state.values })); }
      catch (e) { /* التخزين مش متاح — الحساب شغال عادي */ }
    }
    function numericValues(calc) {
      var v = {};
      calc.fields.forEach(function (f) {
        var raw = state.values[calc.id][f.key];
        v[f.key] = f.type === 'text' ? raw : parseNumber(raw);
      });
      return v;
    }
    function renderChips() {
      chipsEl.innerHTML = CALCS.map(function (c) {
        return '<button type="button" role="tab" class="mcalc-chip' + (c.id === state.active ? ' on' : '') +
          '" data-id="' + c.id + '"><span class="ic">' + esc(c.icon) + '</span>' + esc(c.title) + '</button>';
      }).join('');
      Array.prototype.forEach.call(chipsEl.querySelectorAll('.mcalc-chip'), function (btn) {
        btn.addEventListener('click', function () { state.active = btn.dataset.id; save(); render(); });
      });
      var on = chipsEl.querySelector('.mcalc-chip.on');
      if (on && on.scrollIntoView) on.scrollIntoView({ block: 'nearest', inline: 'center' });
    }
    function render() {
      renderChips();
      var calc = CALCS.filter(function (c) { return c.id === state.active; })[0] || CALCS[0];
      var fieldsHtml = calc.fields.map(function (f) {
        var id = 'mcalc-' + calc.id + '-' + f.key, val = state.values[calc.id][f.key];
        var input;
        if (f.type === 'select') {
          input = '<select id="' + id + '" data-key="' + f.key + '">' + f.options.map(function (o) {
            return '<option value="' + o[0] + '"' + (String(val) === String(o[0]) ? ' selected' : '') + '>' + esc(o[1]) + '</option>';
          }).join('') + '</select>';
        } else {
          input = '<input id="' + id + '" data-key="' + f.key + '" value="' + esc(val) + '"' +
            (f.type === 'text' ? ' type="text"' : ' type="number" inputmode="decimal" step="any"') + '>';
        }
        return '<div class="mcalc-field' + (f.wide ? ' wide' : '') + '"><label for="' + id + '">' +
          esc(f.label) + '</label>' + input + (f.hint ? '<div class="mcalc-note">' + esc(f.hint) + '</div>' : '') + '</div>';
      }).join('');
      bodyEl.innerHTML = '<div class="mcalc-panel"><h3>' + esc(calc.title) + '</h3>' +
        '<p class="mcalc-desc">' + esc(calc.desc) + '</p>' +
        '<div class="mcalc-grid">' + fieldsHtml + '</div>' +
        '<div class="mcalc-result" aria-live="polite"></div>' +
        '<div class="mcalc-actions"><button type="button" class="mcalc-btn" data-act="copy">انسخ النتيجة</button>' +
        '<button type="button" class="mcalc-btn ghost" data-act="reset">رجّع الافتراضي</button></div></div>';

      var resultEl = bodyEl.querySelector('.mcalc-result'), lastText = '';
      function compute() {
        try {
          var out = calc.run(numericValues(calc));
          lastText = calc.title + '\n' + out.rows.map(function (r) { return r[0] + ': ' + r[1]; }).join('\n') +
            (out.verdict ? '\n' + out.verdict : '');
          resultEl.innerHTML = '<div class="mcalc-out">' + out.rows.map(function (r) {
            return '<div class="mcalc-row' + (r[2] ? ' strong' : '') + '"><b>' + esc(r[0]) +
              '</b><span class="val">' + esc(r[1]) + '</span></div>';
          }).join('') + '</div>' +
            (out.verdict ? '<div class="mcalc-verdict">' + esc(out.verdict) + '</div>' : '') +
            (out.note ? '<p class="mcalc-note">' + esc(out.note) + '</p>' : '');
        } catch (e) {
          lastText = '';
          resultEl.innerHTML = '<div class="mcalc-err">راجع الأرقام: ' + esc(e.message) + '</div>';
        }
      }
      Array.prototype.forEach.call(bodyEl.querySelectorAll('[data-key]'), function (input) {
        input.addEventListener('input', function () {
          state.values[calc.id][input.dataset.key] = input.value; save(); compute();
        });
        input.addEventListener('change', function () {
          state.values[calc.id][input.dataset.key] = input.value; save(); compute();
        });
      });
      bodyEl.querySelector('[data-act="copy"]').addEventListener('click', function () {
        if (lastText && navigator.clipboard) navigator.clipboard.writeText(lastText);
      });
      bodyEl.querySelector('[data-act="reset"]').addEventListener('click', function () {
        calc.fields.forEach(function (f) { state.values[calc.id][f.key] = f.def; });
        save(); render();
      });
      compute();
    }
    render();
    return { refresh: render,
      open: function (id) { if (CALCS.some(function (c) { return c.id === id; })) { state.active = id; save(); render(); } } };
  }

  var api = { mount: mount, formulas: formulas,
    calculators: CALCS.map(function (c) { return { id: c.id, title: c.title, desc: c.desc }; }),
    format: { money: fmtMoney, pct: fmtPct, num: fmtNum, years: fmtYears } };
  global.MeyerCalculators = api;
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
})(typeof window !== 'undefined' ? window : globalThis);
