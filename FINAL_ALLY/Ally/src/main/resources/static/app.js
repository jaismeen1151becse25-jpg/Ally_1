var data = {
    summary: {},
    transactions: [],
    budgets: [],
    goals: [],
    groups: [],
    lending: [],
    subscriptions: [],
    reminders: [],
    challenges: [],
    reports: {}
};

var user = {};

var currentPage = 'overview';
var charts = {};

var categoryIcons = {
    Food: '🍔', Shopping: '🛍️', Travel: '🚆', Education: '📚', Entertainment: '🎬',
    Health: '💊', Salary: '💼', Allowance: '🪙', Other: '📦'
};

var pageNames = {
    overview: 'Overview', transactions: 'Transactions', budgets: 'Budgets',
    goals: 'Savings & wishlist', afford: 'Can I afford it?', groups: 'Group expenses',
    lending: 'Lending & borrowing', subscriptions: 'Subscriptions',
    reminders: 'Bill reminders', challenges: 'Savings challenges'
};

var chartColors = ['#557b67', '#a9c4b2', '#e9c46a', '#8da6a0', '#c9906a', '#9fb9d6', '#c9d6ca', '#d98c8c'];

var tips = [
    'Pay yourself first. Move savings out before you spend.',
    'Wait 24 hours before any non-essential purchase.',
    'Small daily expenses add up faster than you think.',
    'Review your subscriptions once a month.',
    'Even ₹100 a day becomes ₹36,500 in a year.'
];


function byId(id) {
    return document.getElementById(id);
}

function money(n) {
    return '₹' + Number(n || 0).toLocaleString('en-IN', { maximumFractionDigits: 2 });
}

function esc(text) {
    return String(text == null ? '' : text)
        .replace(/&/g, '&amp;')
        .replace(/</g, '&lt;')
        .replace(/>/g, '&gt;')
        .replace(/"/g, '&quot;');
}

function icon(category) {
    return categoryIcons[category] || '📦';
}

function todayString() {
    return new Date().toISOString().slice(0, 10);
}

function daysUntil(dateString) {
    var target = new Date(dateString + 'T00:00:00');
    var today = new Date();
    today.setHours(0, 0, 0, 0);
    return Math.round((target - today) / 86400000);
}

function prettyDate(dateString) {
    if (!dateString) return '';
    return new Date(dateString + 'T00:00:00').toLocaleDateString('en-IN', { day: 'numeric', month: 'short' });
}

function percent(part, whole) {
    if (!whole || Number(whole) === 0) return 0;
    return Math.round(100 * Number(part) / Number(whole));
}

function dueText(dateString) {
    var d = daysUntil(dateString);
    if (d < 0) return Math.abs(d) + ' day' + (d === -1 ? '' : 's') + ' overdue';
    if (d === 0) return 'Due today';
    if (d === 1) return 'Due tomorrow';
    return 'Due in ' + d + ' days';
}

function bar(pct, extraClass) {
    var level = pct > 100 ? 'over' : (pct > 85 ? 'warn' : '');
    return '<div class="bar ' + (extraClass || '') + '"><i class="' + level + '" data-width="' + Math.min(100, pct) + '"></i></div>';
}

function animateBars() {
    setTimeout(function () {
        document.querySelectorAll('.bar i[data-width]').forEach(function (el) {
            el.style.width = el.dataset.width + '%';
        });
    }, 60);
}

function countTo(id, value) {
    var el = byId(id);
    var steps = 25;
    var step = 0;
    var timer = setInterval(function () {
        step++;
        el.textContent = money(value * step / steps);
        if (step >= steps) {
            clearInterval(timer);
            el.textContent = money(value);
        }
    }, 22);
}

function reportRow(c, showCount) {
    return '<div><div class="row-top"><b>' + icon(c.category) + ' ' + esc(c.category) + '</b>'
         + '<span>' + money(c.total) + ' · ' + c.percent + '%' + (showCount ? ' · ' + c.count + (c.count === 1 ? ' item' : ' items') : '') + '</span></div>'
         + bar(c.percent, 'thin') + '</div>';
}

function optionsSelected(list, value) {
    if (value && list.indexOf(value) === -1) list = list.concat([value]);
    return list.map(function (item) {
        return '<option' + (item === value ? ' selected' : '') + '>' + esc(item) + '</option>';
    }).join('');
}

function showToast(message) {
    var toast = byId('toast');
    toast.textContent = message;
    toast.classList.add('show');
    setTimeout(function () { toast.classList.remove('show'); }, 2600);
}

function confetti() {
    for (var i = 0; i < 60; i++) {
        var piece = document.createElement('div');
        piece.className = 'confetti';
        piece.style.left = Math.random() * 100 + 'vw';
        piece.style.background = chartColors[i % chartColors.length];
        piece.style.animationDelay = Math.random() * 0.6 + 's';
        document.body.appendChild(piece);
        setTimeout(function (p) { p.remove(); }, 3200, piece);
    }
}


async function callApi(path, method, body) {
    var options = { method: method || 'GET', headers: { 'Content-Type': 'application/json' } };
    if (body) {
        options.body = JSON.stringify(body);
    }

    var response = await fetch('/api' + path, options);

    if (response.status === 401 && path.indexOf('/auth/') !== 0) {
        location.href = '/login.html';
        throw new Error('Please log in');
    }
    var json = await response.json();

    if (!response.ok) {
        throw new Error(json.error || 'Something went wrong');
    }
    return json;
}

async function loadAll() {
    try {
        var results = await Promise.all([
            callApi('/summary'), callApi('/transactions'), callApi('/budgets'), callApi('/goals'),
            callApi('/groups'), callApi('/lending'),
            callApi('/subscriptions'), callApi('/reminders'), callApi('/challenges'),
            callApi('/reports')
        ]);

        data.summary = results[0];
        data.transactions = results[1];
        data.budgets = results[2];
        data.goals = results[3];
        data.groups = results[4];
        data.lending = results[5];
        data.subscriptions = results[6];
        data.reminders = results[7];
        data.challenges = results[8];
        data.reports = results[9];

        renderAll();
    } catch (err) {
        console.log(err);
        showToast('Could not load data. Check db.properties and that MySQL is running.');
    }
}

async function doAction(path, method, body, message) {
    try {
        await callApi(path, method, body);
        await loadAll();
        showToast(message);
    } catch (err) {
        showToast(err.message);
    }
}

function removeItem(resource, id) {
    if (confirm('Are you sure you want to delete this?')) {
        doAction('/' + resource + '/' + id, 'DELETE', null, 'Deleted');
    }
}


function showPage(id) {
    currentPage = id;
    document.querySelectorAll('.page').forEach(function (p) {
        p.classList.toggle('active', p.id === id);
    });
    document.querySelectorAll('.sidebar nav button').forEach(function (b) {
        b.classList.toggle('active', b.dataset.page === id);
    });
    byId('crumb').textContent = pageNames[id];
    byId('sidebar').classList.remove('open');
    location.hash = id;
    window.scrollTo(0, 0);

    drawCharts();
    animateBars();
}

document.querySelectorAll('.sidebar nav button').forEach(function (button) {
    button.onclick = function () { showPage(button.dataset.page); };
});

byId('menuBtn').onclick = function () {
    byId('sidebar').classList.toggle('open');
};

byId('themeBtn').onclick = function () {
    var dark = document.documentElement.getAttribute('data-theme') === 'dark';
    if (dark) {
        document.documentElement.removeAttribute('data-theme');
        localStorage.setItem('allyTheme', 'light');
    } else {
        document.documentElement.setAttribute('data-theme', 'dark');
        localStorage.setItem('allyTheme', 'dark');
    }
    byId('themeBtn').textContent = dark ? '🌙' : '☀️';
    drawCharts();
};


function renderAll() {
    renderOverview();
    renderTransactions();
    renderBudgets();
    renderGoals();
    renderGroups();
    renderLending();
    renderSubscriptions();
    renderReminders();
    renderChallenges();
    renderSpendingReport();
    renderLendingReport();
    renderSubscriptionReport();
    renderInsights();
    drawCharts();
    animateBars();
}

function totalBudgetLimit() {
    var total = 0;
    data.budgets.forEach(function (b) { total += Number(b.budgetLimit); });
    return total;
}

function totalBudgetSpent() {
    var total = 0;
    data.budgets.forEach(function (b) { total += Number(b.spent); });
    return total;
}

function renderOverview() {
    var s = data.summary;
    var hour = new Date().getHours();
    var hello = hour < 12 ? 'Good morning' : (hour < 17 ? 'Good afternoon' : 'Good evening');
    byId('greeting').textContent = user.name ? hello + ', ' + user.name.split(' ')[0] : hello;

    countTo('balance', Number(s.balance));
    countTo('income', Number(s.income));
    countTo('expenses', Number(s.expenses));
    countTo('left', totalBudgetLimit() - totalBudgetSpent());

    var html = '';
    data.budgets.slice(0, 5).forEach(function (b) {
        var pct = percent(b.spent, b.budgetLimit);
        html += '<div><div class="row-top"><b>' + icon(b.category) + ' ' + esc(b.category) + '</b>'
              + '<span>' + money(b.spent) + ' / ' + money(b.budgetLimit) + '</span></div>' + bar(pct) + '</div>';
    });
    byId('budgetPreview').innerHTML = html || '<div class="empty">No budgets yet. Set one to start tracking.</div>';

    html = '';
    data.transactions.slice(0, 6).forEach(function (t) { html += transactionRow(t, false); });
    byId('recent').innerHTML = html || '<div class="empty">No transactions yet.</div>';

    html = '';
    var pending = data.reminders.filter(function (r) { return r.status !== 'PAID'; });
    pending.slice(0, 5).forEach(function (r) {
        var late = r.status === 'OVERDUE';
        html += '<div class="tx"><div class="tx-icon">' + (late ? '🚨' : '🔔') + '</div>'
              + '<div class="tx-info"><strong>' + esc(r.title) + '</strong>'
              + '<small class="' + (late ? 'negative' : '') + '">' + dueText(r.due) + '</small></div>'
              + '<span class="tx-amount">' + money(r.amount) + '</span></div>';
    });
    byId('upcoming').innerHTML = html || '<div class="empty">All clear! No bills waiting.</div>';

    html = '';
    data.goals.slice(0, 4).forEach(function (g) {
        html += '<div><div class="row-top"><b>🌟 ' + esc(g.name) + '</b><span>' + money(g.saved) + ' / ' + money(g.target) + '</span></div>'
              + bar(percent(g.saved, g.target)) + '</div>';
    });
    byId('goalPreview').innerHTML = html || '<div class="empty">Your goals will appear here.</div>';

    renderHealth();
    byId('sideTip').textContent = tips[new Date().getDate() % tips.length];
}

function renderInsights() {
    var spending = data.reports.spending;
    var lending = data.reports.lending;
    var subs = data.reports.subscriptions;
    var lines = [];

    if (spending.lastMonthSameDays > 0) {
        var more = spending.changePercent > 0;
        lines.push((more ? '📈' : '📉') + ' You have spent ' + Math.abs(spending.changePercent) + '% ' + (more ? 'more' : 'less')
                 + ' than in the same days of last month.');
    }
    if (spending.expenses > 0) {
        lines.push('🔮 At this pace you will spend about ' + money(spending.projectedMonthEnd) + ' by the end of the month.');
    }
    if (spending.categories.length > 0) {
        var top = spending.categories[0];
        lines.push(icon(top.category) + ' ' + top.category + ' is your biggest category: ' + top.percent + '% of this month\'s spending.');
    }

    var risky = data.budgets.filter(function (b) {
        return Number(b.spent) <= Number(b.budgetLimit) && Number(b.projected) > Number(b.budgetLimit);
    }).map(function (b) { return b.category; });
    if (risky.length > 0) {
        lines.push('⚠️ ' + risky.join(', ') + ' may go over budget if you keep spending like this.');
    }

    if (lending.overdueCount > 0) {
        lines.push('🔔 ' + lending.overdueCount + ' lending record(s) are overdue, ' + money(lending.overdueAmount) + ' in total.');
    }
    if (subs.renewingSoon.length > 0) {
        lines.push('📺 ' + subs.renewingSoon.length + ' subscription(s) renew in the next 30 days (' + money(subs.renewingTotal) + ').');
    }

    byId('insights').innerHTML = lines.map(function (line) {
        return '<div class="insight">' + line + '</div>';
    }).join('') || '<div class="empty">Add a few transactions and Ally will start spotting patterns.</div>';
}

function renderHealth() {
    var income = Number(data.summary.income);
    var expenses = Number(data.summary.expenses);
    var score = 50;
    var notes = [];

    if (data.transactions.length === 0) {
        byId('healthScore').textContent = '0';
        byId('healthRing').style.setProperty('--score', 0);
        return;
    }

    if (income > 0) {
        var rate = (income - expenses) / income;
        score += Math.max(-25, Math.min(30, rate * 60));
        notes.push('You are saving ' + Math.round(rate * 100) + '% of your income.');
    }

    var overBudget = data.budgets.filter(function (b) { return Number(b.spent) > Number(b.budgetLimit); }).length;
    if (data.budgets.length > 0 && overBudget === 0) {
        score += 10;
        notes.push('Every budget is on track.');
    }
    if (overBudget > 0) {
        score -= overBudget * 7;
        notes.push(overBudget + ' budget(s) crossed the limit.');
    }

    var overdue = data.reminders.filter(function (r) { return r.status === 'OVERDUE'; }).length;
    score -= Math.min(20, overdue * 10);
    if (overdue > 0) notes.push(overdue + ' bill(s) overdue.');

    if (data.goals.length > 0) score += 5;

    score = Math.round(Math.max(0, Math.min(100, score)));
    var label = score >= 75 ? 'Looking great 🌿' : (score >= 50 ? 'Doing okay 🙂' : 'Needs attention ⚠️');

    byId('healthScore').textContent = score;
    byId('healthLabel').textContent = label;
    byId('healthText').textContent = notes.join(' ') || 'Keep adding data for a better score.';
    setTimeout(function () { byId('healthRing').style.setProperty('--score', score); }, 100);
}

function transactionRow(t, showDelete) {
    var isIncome = t.type === 'INCOME';
    var html = '<div class="tx"><div class="tx-icon">' + icon(t.category) + '</div>'
             + '<div class="tx-info"><strong>' + esc(t.title) + '</strong><small>' + esc(t.category) + ' · ' + prettyDate(t.date) + '</small></div>'
             + '<span class="tx-amount ' + (isIncome ? 'positive' : '') + '">' + (isIncome ? '+' : '−') + money(t.amount) + '</span>';
    if (showDelete) {
        html += '<button class="x-btn" title="Edit" onclick="openModal(\'editTransaction\',' + t.id + ')">✏️</button>'
              + '<button class="x-btn" title="Delete" onclick="removeItem(\'transactions\',' + t.id + ')">🗑</button>';
    }
    return html + '</div>';
}

function renderTransactions() {
    var filter = byId('categoryFilter');
    if (filter.options.length === 0) {
        var cats = ['Food', 'Shopping', 'Travel', 'Education', 'Entertainment', 'Health', 'Salary', 'Allowance', 'Other'];
        filter.innerHTML = '<option value="">All categories</option>' + cats.map(function (c) {
            return '<option>' + c + '</option>';
        }).join('');
    }

    var search = byId('searchBox').value.toLowerCase();
    var type = byId('typeFilter').value;
    var category = byId('categoryFilter').value;

    var list = data.transactions.filter(function (t) {
        if (search && t.title.toLowerCase().indexOf(search) === -1) return false;
        if (type && t.type !== type) return false;
        if (category && t.category !== category) return false;
        return true;
    });

    var totalIn = 0, totalOut = 0, html = '';
    list.forEach(function (t) {
        if (t.type === 'INCOME') totalIn += Number(t.amount);
        else totalOut += Number(t.amount);
        html += transactionRow(t, true);
    });

    byId('txCount').textContent = list.length;
    byId('txIn').textContent = money(totalIn);
    byId('txOut').textContent = money(totalOut);
    byId('allTransactions').innerHTML = html || '<div class="empty">No transactions match. Try changing the filters.</div>';
}

function renderSpendingReport() {
    var r = data.reports.spending;
    byId('reportTag').textContent = monthLabel(r.month) + ' ' + r.month.slice(0, 4);
    byId('repAverage').textContent = money(r.averagePerDay);
    byId('repProjected').textContent = money(r.projectedMonthEnd);
    byId('repSavings').textContent = r.savingsRate + '%';

    var change = byId('repChange');
    if (r.lastMonthSameDays > 0) {
        change.textContent = (r.changePercent > 0 ? '▲ ' : (r.changePercent < 0 ? '▼ ' : '')) + Math.abs(r.changePercent) + '%';
        change.className = r.changePercent > 0 ? 'negative' : 'positive';
    } else {
        change.textContent = '–';
        change.className = '';
    }

    byId('categoryReport').innerHTML = r.categories.map(function (c) { return reportRow(c, true); }).join('')
        || '<div class="empty">No expenses yet this month.</div>';

    byId('topExpenses').innerHTML = r.topExpenses.map(function (t) { return transactionRow(t, false); }).join('')
        || '<div class="empty">Nothing spent yet this month.</div>';
}

function exportCsv() {
    window.location.href = '/api/files/export';
    showToast('Downloading CSV...');
}

function renderBudgets() {
    var limit = totalBudgetLimit();
    var spent = totalBudgetSpent();
    byId('budgetTotal').textContent = money(limit);
    byId('budgetSpent').textContent = money(spent);
    byId('budgetRemain').textContent = money(limit - spent);

    var html = '';
    data.budgets.forEach(function (b) {
        var pct = percent(b.spent, b.budgetLimit);
        var left = Number(b.budgetLimit) - Number(b.spent);
        var badge = pct > 100 ? '<span class="badge red">Over budget</span>'
                  : (pct > 85 ? '<span class="badge amber">Almost there</span>' : '<span class="badge">On track</span>');

        var forecast = '';
        if (pct <= 100 && Number(b.projected) > Number(b.budgetLimit)) {
            forecast = '<p class="forecast bad">📈 On pace for ' + money(b.projected) + ', about ' + money(Number(b.projected) - Number(b.budgetLimit)) + ' over.</p>';
        } else if (pct <= 100) {
            forecast = '<p class="forecast">📈 On pace for ' + money(b.projected) + ' this month.</p>';
        }

        html += '<article class="panel"><div class="card-top"><div><h3>' + icon(b.category) + ' ' + esc(b.category) + '</h3><p>Monthly limit</p></div>'
              + '<button class="x-btn" onclick="removeItem(\'budgets\',' + b.id + ')">🗑</button></div>'
              + '<div class="big-num">' + money(b.spent) + ' <small>of ' + money(b.budgetLimit) + '</small></div>'
              + bar(pct)
              + '<div class="row-top" style="margin-top:14px"><span>' + pct + '% used · ' + (left >= 0 ? money(left) + ' left' : money(-left) + ' over') + '</span>' + badge + '</div>'
              + forecast + '</article>';
    });
    byId('allBudgets').innerHTML = html || '<div class="panel empty">No budgets set yet. Click "Set a budget" to add one.</div>';
}

function copyBudgets() {
    doAction('/budgets/copy', 'POST', {}, 'Last month\'s budgets copied ✅');
}

function renderGoals() {
    var totalSaved = 0;
    data.goals.forEach(function (g) { totalSaved += Number(g.saved); });
    byId('goalsSaved').textContent = money(totalSaved);

    var html = '';
    data.goals.forEach(function (g) {
        var pct = percent(g.saved, g.target);
        var remaining = Math.max(0, Number(g.target) - Number(g.saved));
        var info = 'No deadline';

        if (pct >= 100) {
            info = '🎉 Goal reached!';
        } else if (g.deadline) {
            info = 'Deadline ' + prettyDate(g.deadline) + ' · ' + Math.max(0, daysUntil(g.deadline)) + ' days left';
        }
        var plan = '';
        if (remaining > 0 && Number(g.monthly) > 0) {
            plan = '<p style="margin-top:6px">At ' + money(g.monthly) + '/month you will finish in about ' + Math.ceil(remaining / Number(g.monthly)) + ' month(s).</p>';
        }
        if (Number(g.neededMonthly) > 0) {
            var short = Number(g.neededMonthly) - Number(g.monthly);
            plan += '<p class="forecast ' + (short > 0 ? 'bad' : '') + '">🎯 Deadline needs ' + money(g.neededMonthly) + '/month. '
                  + (Number(g.monthly) <= 0 ? 'Set a monthly plan to stay on track.'
                     : (short > 0 ? 'Your plan is ' + money(short) + '/month short.' : 'Your plan is enough ✅')) + '</p>';
        }

        var history = '';
        if (g.history && g.history.length > 0) {
            history = '<div class="sub-title">RECENT TOP-UPS</div>' + g.history.slice(0, 3).map(function (h) {
                return '<div class="line-item"><span>' + prettyDate(h.date) + '</span><b class="positive">+' + money(h.amount) + '</b></div>';
            }).join('');
        }

        html += '<article class="panel"><div class="card-top"><h3>🌟 ' + esc(g.name) + '</h3>'
              + '<button class="x-btn" onclick="removeItem(\'goals\',' + g.id + ')">🗑</button></div>'
              + '<div class="big-num">' + money(g.saved) + ' <small>of ' + money(g.target) + '</small></div>'
              + bar(pct)
              + '<p style="margin-top:12px">' + pct + '% saved · ' + info + '</p>' + plan + history
              + '<div class="card-actions"><button class="mini-btn" onclick="openModal(\'goalMoney\',' + g.id + ')">＋ Add money</button>'
              + (g.url ? '<a class="mini-btn" target="_blank" rel="noopener" href="' + esc(g.url) + '">View product ↗</a>' : '')
              + '</div></article>';
    });
    byId('allGoals').innerHTML = html || '<div class="panel empty">No savings goals yet. Create one to get started.</div>';
}

function renderGroups() {
    var html = '';
    data.groups.forEach(function (g) {
        var chips = g.members.map(function (m) { return '<span class="chip">' + esc(m) + '</span>'; }).join('');

        var balances = '';
        Object.keys(g.balances).forEach(function (name) {
            var b = g.balances[name];
            balances += '<div class="line-item"><span>' + esc(name) + '</span><b class="' + (b >= 0 ? 'positive' : 'negative') + '">'
                      + (b >= 0 ? 'gets back ' : 'owes ') + money(Math.abs(b)) + '</b></div>';
        });

        var settle = g.settlements.map(function (s, i) {
            return '<div class="settle"><span><b>' + esc(s.from) + '</b> pays <b>' + esc(s.to) + '</b> ' + money(s.amount) + '</span>'
                 + '<button class="mini-btn" onclick="settlePayment(' + g.id + ',' + i + ')">Mark paid</button></div>';
        }).join('') || '<div class="settle">Everyone is settled up 🎉</div>';

        var expenses = g.expenses.slice(0, 4).map(function (e) {
            return '<div class="line-item"><span>' + esc(e.description) + ' <small>· ' + esc(e.paidBy) + ' paid</small></span>'
                 + '<span><b>' + money(e.amount) + '</b> <button class="x-btn" title="Delete expense" onclick="removeItem(\'expenses\',' + e.id + ')">🗑</button></span></div>';
        }).join('') || '<div class="empty">No expenses yet.</div>';

        var payments = g.payments.slice(0, 3).map(function (p) {
            return '<div class="line-item"><span>' + esc(p.from) + ' → ' + esc(p.to) + ' <small>· ' + prettyDate(p.date) + '</small></span>'
                 + '<span><b class="positive">' + money(p.amount) + '</b> <button class="x-btn" title="Undo payment" onclick="removeItem(\'payments\',' + p.id + ')">↩</button></span></div>';
        }).join('');

        html += '<article class="panel"><div class="card-top"><div><h3>' + esc(g.name) + '</h3><p>' + esc(g.purpose) + ' · ' + money(g.total) + ' spent</p></div>'
              + '<button class="x-btn" onclick="removeItem(\'groups\',' + g.id + ')">🗑</button></div>'
              + '<div class="chips">' + chips + '</div>'
              + '<div class="sub-title">BALANCES</div>' + balances
              + '<div class="sub-title">HOW TO SETTLE UP</div>' + settle
              + '<div class="sub-title">RECENT EXPENSES</div>' + expenses
              + (payments ? '<div class="sub-title">PAYMENTS MADE</div>' + payments : '')
              + '<div class="card-actions"><button class="mini-btn" onclick="openModal(\'groupExpense\',' + g.id + ')">＋ Add expense</button></div></article>';
    });
    byId('allGroups').innerHTML = html || '<div class="panel empty">No groups yet. Create one for your roommates or friends.</div>';
}

function settlePayment(groupId, index) {
    var group = data.groups.filter(function (g) { return g.id == groupId; })[0];
    var s = group.settlements[index];
    doAction('/groups/' + groupId + '/payments', 'POST', { from: s.from, to: s.to, amount: s.amount }, 'Payment recorded ✅');
}

function lendingRow(r) {
    var paidPct = 100 - percent(r.remaining, r.amount);
    var late = r.status === 'PENDING' && r.due && daysUntil(r.due) < 0;
    var status = r.status === 'SETTLED' ? '<span class="badge">Settled</span>'
               : (late ? '<span class="badge red">Overdue</span>' : '<span class="badge amber">Pending</span>');

    return '<div><div class="card-top" style="margin-bottom:6px"><div><b>' + esc(r.person) + '</b><br><small style="color:var(--muted)">'
         + (esc(r.note) || 'No note') + (r.due ? ' · due ' + prettyDate(r.due) : '') + '</small></div>'
         + '<div style="text-align:right"><b>' + money(r.remaining) + '</b><br><small style="color:var(--muted)">of ' + money(r.amount) + '</small></div></div>'
         + bar(paidPct, 'thin')
         + '<div class="card-actions" style="margin-top:12px">' + status
         + (r.status === 'PENDING' ? '<button class="mini-btn" onclick="openModal(\'repay\',' + r.id + ')">Record repayment</button>'
                                   + '<button class="mini-btn" onclick="openModal(\'extend\',' + r.id + ')">Extend due date</button>' : '')
         + '<button class="mini-btn red" onclick="removeItem(\'lending\',' + r.id + ')">Delete</button></div></div>';
}

function renderLending() {
    var lent = 0, borrowed = 0, pending = 0;
    var lentHtml = '', borrowedHtml = '';

    data.lending.forEach(function (r) {
        if (r.status === 'PENDING') {
            pending++;
            if (r.direction === 'LENT') lent += Number(r.remaining);
            else borrowed += Number(r.remaining);
        }
        if (r.direction === 'LENT') lentHtml += lendingRow(r);
        else borrowedHtml += lendingRow(r);
    });

    byId('lentTotal').textContent = money(lent);
    byId('borrowedTotal').textContent = money(borrowed);
    byId('pendingCount').textContent = pending;
    byId('lentList').innerHTML = lentHtml || '<div class="empty">You have not lent anyone money.</div>';
    byId('borrowedList').innerHTML = borrowedHtml || '<div class="empty">You have not borrowed anything.</div>';
}

function renderLendingReport() {
    var r = data.reports.lending;

    byId('lendNet').textContent = (r.net < 0 ? '−' : '') + money(Math.abs(r.net));
    byId('lendNet').className = r.net >= 0 ? 'positive' : 'negative';
    byId('lendNetText').textContent = r.net > 0 ? 'People owe you more than you owe' : (r.net < 0 ? 'You owe more than you are owed' : 'All even');

    byId('lendOverdue').textContent = r.overdueCount;
    byId('lendOverdue').className = r.overdueCount > 0 ? 'negative' : '';
    byId('lendOverdueText').textContent = r.overdueCount > 0 ? money(r.overdueAmount) + ' past the due date' : 'Nothing is late';

    byId('lendDebtor').textContent = r.biggestDebtor || '–';
}

function renderSubscriptions() {
    var active = 0, html = '';

    data.subscriptions.forEach(function (s) {
        if (s.active) {
            active++;
        }
        var renew = s.renewal ? (daysUntil(s.renewal) >= 0 ? 'Renews in ' + daysUntil(s.renewal) + ' days' : 'Renewed ' + prettyDate(s.renewal)) : 'No renewal date';

        html += '<article class="panel" style="' + (s.active ? '' : 'opacity:.55') + '"><div class="card-top"><div style="display:flex;gap:14px;align-items:center">'
              + '<div class="tx-icon">' + esc(s.name.charAt(0).toUpperCase()) + '</div><div><h3>' + esc(s.name) + '</h3><p>' + esc(s.category) + '</p></div></div>'
              + '<button class="x-btn" onclick="removeItem(\'subscriptions\',' + s.id + ')">🗑</button></div>'
              + '<div class="big-num">' + money(s.amount) + ' <small>/ ' + s.cycle.toLowerCase() + '</small></div>'
              + '<p>' + (s.active ? renew : 'Paused') + '</p>'
              + '<div class="card-actions">'
              + (s.active && s.renewal ? '<button class="mini-btn" onclick="openModal(\'renewSub\',' + s.id + ')">🔁 Renewed</button>' : '')
              + '<button class="mini-btn" onclick="doAction(\'/subscriptions/' + s.id + '/toggle\',\'POST\',{},\'Updated\')">'
              + (s.active ? '⏸ Pause' : '▶ Resume') + '</button></div></article>';
    });

    byId('subMonthly').textContent = money(Math.round(data.reports.subscriptions.monthlyTotal));
    byId('subYearly').textContent = money(Math.round(data.reports.subscriptions.yearlyTotal));
    byId('subActive').textContent = active;
    byId('allSubs').innerHTML = html || '<div class="panel empty">No subscriptions tracked yet.</div>';
}

function renderSubscriptionReport() {
    var r = data.reports.subscriptions;

    byId('subCostliest').textContent = r.mostExpensive ? 'Per month · costliest: ' + r.mostExpensive : 'Active subscriptions, per month';
    byId('subCategories').innerHTML = r.byCategory.map(function (c) { return reportRow(c, false); }).join('')
        || '<div class="empty">No active subscriptions.</div>';

    byId('subRenewTotal').textContent = r.renewingSoon.length > 0 ? 'Next 30 days · ' + money(r.renewingTotal) + ' in total' : 'Next 30 days';
    byId('subRenewing').innerHTML = r.renewingSoon.map(function (s) {
        var d = daysUntil(s.renewal);
        return '<div class="tx"><div class="tx-icon">' + esc(s.name.charAt(0).toUpperCase()) + '</div>'
             + '<div class="tx-info"><strong>' + esc(s.name) + '</strong><small>' + (d === 0 ? 'Today' : 'In ' + d + ' day' + (d === 1 ? '' : 's')) + ' · ' + prettyDate(s.renewal) + '</small></div>'
             + '<span class="tx-amount">' + money(s.amount) + '</span></div>';
    }).join('') || '<div class="empty">Nothing renews in the next 30 days.</div>';
}

function reminderRow(r) {
    var html = '<div><div class="card-top" style="margin-bottom:8px"><div><b>' + esc(r.title) + '</b><br><small style="color:var(--muted)">'
             + prettyDate(r.due) + (r.status === 'PAID' ? '' : ' · ' + dueText(r.due)) + '</small></div><b>' + money(r.amount) + '</b></div>'
             + '<div class="card-actions" style="margin-top:6px">';
    if (r.status !== 'PAID') {
        html += '<button class="mini-btn" onclick="openModal(\'payBill\',' + r.id + ')">Mark paid</button>';
    }
    if (r.repeatMonthly) {
        html += '<span class="badge grey">↻ Every month</span>';
    }
    return html + '<button class="mini-btn red" onclick="removeItem(\'reminders\',' + r.id + ')">Delete</button></div></div>';
}

function renderReminders() {
    var overdue = '', upcoming = '', paid = '';
    data.reminders.forEach(function (r) {
        if (r.status === 'OVERDUE') overdue += reminderRow(r);
        else if (r.status === 'PAID') paid += reminderRow(r);
        else upcoming += reminderRow(r);
    });
    byId('overdueList').innerHTML = overdue || '<div class="empty">Nothing overdue 🎉</div>';
    byId('upcomingList').innerHTML = upcoming || '<div class="empty">No upcoming bills.</div>';
    byId('paidList').innerHTML = paid || '<div class="empty">Nothing paid yet.</div>';
}

function renderChallenges() {
    var html = '';
    data.challenges.forEach(function (c) {
        var pct = percent(c.current, c.target);
        var badge = c.status === 'COMPLETED' ? '<span class="badge">Completed 🏆</span>'
                  : (c.status === 'PAUSED' ? '<span class="badge grey">Paused ⏸</span>' : '<span class="badge amber">Active</span>');
        var daysLeft = c.daysLeft;

        var pace = '';
        if (c.status === 'ACTIVE' && Number(c.target) > Number(c.current)) {
            pace = daysLeft > 0 ? '<p class="forecast">💡 Save ' + money(c.dailyNeeded) + ' a day to finish on time.</p>'
                                : '<p class="forecast bad">⌛ Time is up. ' + money(Number(c.target) - Number(c.current)) + ' short of the target.</p>';
        }

        html += '<article class="panel"><div class="card-top"><h3>🏆 ' + esc(c.title) + '</h3>'
              + '<button class="x-btn" onclick="removeItem(\'challenges\',' + c.id + ')">🗑</button></div>'
              + '<div class="big-num">' + money(c.current) + ' <small>of ' + money(c.target) + '</small></div>'
              + bar(pct)
              + '<div class="row-top" style="margin-top:14px"><span>' + pct + '% · ' + (c.status === 'COMPLETED' ? 'Well done!' : daysLeft + ' days left') + '</span>' + badge + '</div>'
              + pace
              + (c.status !== 'COMPLETED' ? '<div class="card-actions">'
                    + (c.status === 'ACTIVE' ? '<button class="mini-btn" onclick="openModal(\'deposit\',' + c.id + ')">＋ Add deposit</button>' : '')
                    + '<button class="mini-btn" onclick="doAction(\'/challenges/' + c.id + '/pause\',\'POST\',{},\'Updated\')">' + (c.status === 'ACTIVE' ? '⏸ Pause' : '▶ Resume') + '</button></div>' : '')
              + '</article>';
    });
    byId('allChallenges').innerHTML = html || '<div class="panel empty">No challenges yet. Pick one from quick start above!</div>';
}

function startChallenge(title, target, days) {
    doAction('/challenges', 'POST', { title: title, target: target, days: days }, 'Challenge started! 💪');
}


function drawCharts() {
    var dark = document.documentElement.getAttribute('data-theme') === 'dark';
    Chart.defaults.color = dark ? '#8fa59c' : '#74847d';
    Chart.defaults.font.family = 'DM Sans';

    if (currentPage === 'overview') {
        drawTrendChart();
        drawDonut();
    }
}

function makeChart(name, canvasId, config) {
    if (charts[name]) charts[name].destroy();
    charts[name] = new Chart(byId(canvasId), config);
}

function monthLabel(ym) {
    return new Date(ym + '-01T00:00:00').toLocaleDateString('en-IN', { month: 'short' });
}

function thisMonthTotals() {
    var month = data.summary.month;
    var totals = {};
    data.transactions.forEach(function (t) {
        if (t.type === 'EXPENSE' && t.date.slice(0, 7) === month) {
            totals[t.category] = (totals[t.category] || 0) + Number(t.amount);
        }
    });
    return totals;
}

function drawTrendChart() {
    var trend = data.summary.trend || [];
    makeChart('trend', 'trendChart', {
        type: 'bar',
        data: {
            labels: trend.map(function (m) { return monthLabel(m.month); }),
            datasets: [
                { label: 'Income', data: trend.map(function (m) { return m.income; }), backgroundColor: '#557b67', borderRadius: 8 },
                { label: 'Expenses', data: trend.map(function (m) { return m.expenses; }), backgroundColor: '#e9c46a', borderRadius: 8 }
            ]
        },
        options: {
            maintainAspectRatio: false,
            animation: { duration: 1200 },
            plugins: { legend: { position: 'bottom', labels: { usePointStyle: true, padding: 20 } } },
            scales: { x: { grid: { display: false } }, y: { beginAtZero: true, grid: { color: '#8fa59c22' } } }
        }
    });
}

function drawDonut() {
    var totals = thisMonthTotals();
    var labels = Object.keys(totals);
    byId('donutTotal').textContent = money(data.summary.expenses);

    if (labels.length === 0) {
        if (charts.donut) charts.donut.destroy();
        byId('legend').textContent = 'Add expenses to see your breakdown.';
        return;
    }

    makeChart('donut', 'donutChart', {
        type: 'doughnut',
        data: {
            labels: labels,
            datasets: [{ data: Object.values(totals), backgroundColor: chartColors, borderColor: 'transparent', borderWidth: 0, hoverOffset: 10 }]
        },
        options: {
            maintainAspectRatio: false,
            cutout: '74%',
            plugins: { legend: { display: false } },
            animation: { duration: 1200, animateRotate: true }
        }
    });

    byId('legend').innerHTML = labels.map(function (name, i) {
        return '<span><i style="background:' + chartColors[i % chartColors.length] + '"></i>' + esc(name) + '</span>';
    }).join('');
}

function fillAffordFromAlly() {
    byId('available').value = Math.max(0, Math.round(Number(data.summary.lifetimeBalance)));
    byId('monthlyIncome').value = Math.round(Number(data.summary.income));
    showToast('Filled in from your Ally data');
}

var lastCheck = null;

function checkAfford() {
    var name = byId('buyName').value || 'this purchase';
    var price = Number(byId('price').value);
    var balance = Number(byId('available').value);
    var income = Number(byId('monthlyIncome').value);
    var commit = Number(byId('commit').value);

    if (!price || byId('available').value === '' || byId('monthlyIncome').value === '') {
        showToast('Please enter the price, balance and monthly income.');
        return;
    }

    var left = balance - commit - price;
    var shareOfIncome = income > 0 ? Math.round(100 * price / income) : 0;
    var emoji, title, text;

    if (left < 0) {
        emoji = '✋'; title = 'Not just yet';
        var months = income > 0 ? Math.ceil(-left / (income * 0.2)) : 0;
        text = 'You would be short by ' + money(-left) + '.' + (months ? ' Saving 20% of your income, you could afford it in about ' + months + ' month(s).' : '');
    } else if (left < income * 0.2 || shareOfIncome > 40) {
        emoji = '🤨'; title = 'Think twice';
        text = 'You can pay for it, but it leaves very little cushion. Consider waiting or looking for a cheaper option.';
    } else {
        emoji = '🎉'; title = 'Go ahead!';
        text = 'This fits comfortably in your budget and still leaves a healthy buffer.';
    }

    lastCheck = { name: name, price: price };
    byId('affordResult').innerHTML = '<span class="result-emoji">' + emoji + '</span><h3>' + title + '</h3>'
        + '<div class="big-num ' + (left < 0 ? 'negative' : '') + '" style="' + (left < 0 ? 'color:var(--danger)' : '') + '">' + money(left) + '</div>'
        + '<p>' + text + '</p>'
        + '<div class="facts"><span>🛒 ' + esc(name) + ': ' + money(price) + '</span><span>📊 ' + shareOfIncome + '% of monthly income</span></div>'
        + '<button class="btn soft" style="margin-top:22px" onclick="saveCheckAsGoal()">🌟 Save it as a savings goal</button>';
}

async function saveCheckAsGoal() {
    try {
        await callApi('/goals', 'POST', { name: lastCheck.name, target: lastCheck.price, saved: 0 });
        await loadAll();
        showToast('Added to your savings goals 🌟');
        showPage('goals');
    } catch (err) {
        showToast(err.message);
    }
}


var categoryOptions = ['Food', 'Shopping', 'Travel', 'Education', 'Entertainment', 'Health', 'Other'];

function options(list) {
    return list.map(function (item) { return '<option>' + item + '</option>'; }).join('');
}

var forms = {
    transaction: {
        title: 'Add transaction', url: '/transactions',
        fields: function () {
            return '<label>Type<select name="type"><option value="EXPENSE">Expense</option><option value="INCOME">Income</option></select></label>'
                 + '<label>Description<input name="title" required placeholder="Groceries"></label>'
                 + '<label>Category<select name="category">' + options(categoryOptions.concat(['Salary', 'Allowance'])) + '</select></label>'
                 + '<label>Amount (₹)<input name="amount" type="number" min="0.01" step="0.01" required></label>'
                 + '<label>Date<input name="date" type="date" required value="' + todayString() + '"></label>'
                 + '<label>Note<input name="note" placeholder="Optional"></label>';
        }
    },
    editTransaction: {
        title: 'Edit transaction', url: '/transactions/{id}/update',
        fields: function (id) {
            var t = data.transactions.filter(function (x) { return x.id == id; })[0];
            return '<label>Type<select name="type"><option value="EXPENSE"' + (t.type === 'EXPENSE' ? ' selected' : '') + '>Expense</option>'
                 + '<option value="INCOME"' + (t.type === 'INCOME' ? ' selected' : '') + '>Income</option></select></label>'
                 + '<label>Description<input name="title" required value="' + esc(t.title) + '"></label>'
                 + '<label>Category<select name="category">' + optionsSelected(categoryOptions.concat(['Salary', 'Allowance']), t.category) + '</select></label>'
                 + '<label>Amount (₹)<input name="amount" type="number" min="0.01" step="0.01" required value="' + t.amount + '"></label>'
                 + '<label>Date<input name="date" type="date" required value="' + esc(t.date) + '"></label>'
                 + '<label>Note<input name="note" value="' + esc(t.note) + '"></label>';
        }
    },
    budget: {
        title: 'Set a monthly budget', url: '/budgets',
        fields: function () {
            return '<label>Category<select name="category">' + options(categoryOptions) + '</select></label>'
                 + '<label>Monthly limit (₹)<input name="limit" type="number" min="1" required></label>';
        }
    },
    goal: {
        title: 'Create a savings goal', url: '/goals',
        fields: function () {
            return '<label>Goal name<input name="name" required placeholder="New laptop"></label>'
                 + '<label>Target amount (₹)<input name="target" type="number" min="1" required></label>'
                 + '<label>Already saved (₹)<input name="saved" type="number" min="0" value="0"></label>'
                 + '<label>Deadline<input name="deadline" type="date"></label>'
                 + '<label>Product link<input name="url" type="url" placeholder="https://..."></label>'
                 + '<label>Monthly contribution (₹)<input name="monthly" type="number" min="0" value="0"></label>';
        }
    },
    goalMoney: {
        title: 'Add money to goal', url: '/goals/{id}/contribute',
        fields: function () { return '<label>Amount (₹)<input name="amount" type="number" min="1" required autofocus></label>'; }
    },
    group: {
        title: 'New group', url: '/groups',
        fields: function () {
            return '<label>Group name<input name="name" required placeholder="Flat 302 roomies"></label>'
                 + '<label>Purpose<select name="purpose"><option>Roommates</option><option>Friends</option><option>Trip</option><option>Family</option></select></label>'
                 + '<label>Other members (comma separated)<input name="members" placeholder="Aarav, Meera, Kabir"></label>'
                 + '<p style="margin-top:10px;font-size:13px;color:var(--muted)">You are added automatically.</p>';
        }
    },
    groupExpense: {
        title: 'Add group expense', url: '/groups/{id}/expenses',
        fields: function (id) {
            var group = data.groups.filter(function (g) { return g.id == id; })[0];
            return '<label>What was it for?<input name="description" required placeholder="Groceries"></label>'
                 + '<label>Paid by<select name="paidBy">' + options(group.members) + '</select></label>'
                 + '<label>Amount (₹)<input name="amount" type="number" min="1" step="0.01" required></label>'
                 + '<label>Date<input name="date" type="date" value="' + todayString() + '"></label>'
                 + '<p style="margin-top:10px;font-size:13px;color:var(--muted)">Split equally between everyone in the group.</p>';
        }
    },
    lending: {
        title: 'New lending record', url: '/lending',
        fields: function () {
            return '<label>Type<select name="direction"><option value="LENT">I lent money</option><option value="BORROWED">I borrowed money</option></select></label>'
                 + '<label>Person<input name="person" required placeholder="Rohan"></label>'
                 + '<label>Amount (₹)<input name="amount" type="number" min="1" required></label>'
                 + '<label>Due date<input name="due" type="date"></label>'
                 + '<label>Note<input name="note" placeholder="What was it for?"></label>';
        }
    },
    extend: {
        title: 'Extend due date', url: '/lending/{id}/extend',
        fields: function (id) {
            var r = data.lending.filter(function (x) { return x.id == id; })[0];
            return '<label>New due date<input name="due" type="date" required value="' + esc(r.due || todayString()) + '"></label>'
                 + '<p style="margin-top:10px;font-size:13px;color:var(--muted)">For ' + esc(r.person) + ' · ' + money(r.remaining) + ' still to pay.</p>';
        }
    },
    repay: {
        title: 'Record repayment', url: '/lending/{id}/repay',
        fields: function () { return '<label>Amount paid back (₹)<input name="amount" type="number" min="1" required></label>'; }
    },
    subscription: {
        title: 'Add subscription', url: '/subscriptions',
        fields: function () {
            return '<label>Name<input name="name" required placeholder="Netflix"></label>'
                 + '<label>Amount (₹)<input name="amount" type="number" min="1" required></label>'
                 + '<label>Billing cycle<select name="cycle"><option value="MONTHLY">Monthly</option><option value="YEARLY">Yearly</option><option value="WEEKLY">Weekly</option></select></label>'
                 + '<label>Next renewal<input name="renewal" type="date"></label>'
                 + '<label>Category<select name="category">' + options(categoryOptions) + '</select></label>';
        }
    },
    renewSub: {
        title: 'Subscription renewed', url: '/subscriptions/{id}/renew',
        fields: function (id) {
            var s = data.subscriptions.filter(function (x) { return x.id == id; })[0];
            return '<p style="font-size:14px;color:var(--muted)">The next renewal date of <b>' + esc(s.name) + '</b> moves forward by one ' + s.cycle.toLowerCase().replace('ly', '') + '.</p>'
                 + '<label>Save ' + money(s.amount) + ' as an expense?<select name="record"><option value="NO">No, I already logged it</option><option value="YES">Yes, add it to my transactions</option></select></label>';
        }
    },
    payBill: {
        title: 'Mark bill as paid', url: '/reminders/{id}/pay',
        fields: function (id) {
            var r = data.reminders.filter(function (x) { return x.id == id; })[0];
            return '<p style="font-size:14px;color:var(--muted)"><b>' + esc(r.title) + '</b> · ' + money(r.amount)
                 + (r.repeatMonthly ? '<br>Next month\'s bill will be created for you.' : '') + '</p>'
                 + '<label>Save it as an expense?<select name="record"><option value="NO">No, I already logged it</option><option value="YES">Yes, add it to my transactions</option></select></label>'
                 + '<label>Category (if saved)<select name="category">' + options(categoryOptions) + '</select></label>';
        }
    },
    reminder: {
        title: 'Add bill reminder', url: '/reminders',
        fields: function () {
            return '<label>Bill name<input name="title" required placeholder="Electricity bill"></label>'
                 + '<label>Amount (₹)<input name="amount" type="number" min="0"></label>'
                 + '<label>Due date<input name="due" type="date" required value="' + todayString() + '"></label>'
                 + '<label>Repeat<select name="repeat"><option value="NO">Just once</option><option value="MONTHLY">Every month</option></select></label>'
                 + '<label>Note<input name="note" placeholder="Optional"></label>';
        }
    },
    challenge: {
        title: 'Custom challenge', url: '/challenges',
        fields: function () {
            return '<label>Challenge name<input name="title" required placeholder="Save for concert"></label>'
                 + '<label>Target amount (₹)<input name="target" type="number" min="1" required></label>'
                 + '<label>Duration (days)<input name="days" type="number" min="1" value="30"></label>';
        }
    },
    deposit: {
        title: 'Add deposit', url: '/challenges/{id}/deposit',
        fields: function () { return '<label>Amount (₹)<input name="amount" type="number" min="1" required></label>'; }
    }
};

var openForm = '';
var openId = null;

function openModal(name, id) {
    openForm = name;
    openId = id;
    byId('modalTitle').textContent = forms[name].title;
    byId('fields').innerHTML = forms[name].fields(id);
    byId('overlay').classList.add('show');
}

function closeModal() {
    byId('overlay').classList.remove('show');
}

byId('overlay').onclick = function (e) {
    if (e.target === byId('overlay')) closeModal();
};

byId('form').onsubmit = async function (e) {
    e.preventDefault();
    var formData = Object.fromEntries(new FormData(e.target));
    var url = forms[openForm].url.replace('{id}', openId);

    var finishing = false;
    if (openForm === 'deposit') {
        var c = data.challenges.filter(function (x) { return x.id == openId; })[0];
        finishing = c && Number(c.target) > 0 && Number(c.current) + Number(formData.amount) >= Number(c.target);
    }
    if (openForm === 'goalMoney') {
        var g = data.goals.filter(function (x) { return x.id == openId; })[0];
        finishing = g && Number(g.saved) < Number(g.target) && Number(g.saved) + Number(formData.amount) >= Number(g.target);
    }

    try {
        await callApi(url, 'POST', formData);
        closeModal();
        await loadAll();
        showToast('Saved successfully ✅');
        if (finishing) confetti();
    } catch (err) {
        showToast(err.message);
    }
};


byId('todayDate').textContent = new Date().toLocaleDateString('en-IN', { weekday: 'short', day: 'numeric', month: 'short', year: 'numeric' });
if (localStorage.getItem('allyTheme') === 'dark') {
    byId('themeBtn').textContent = '☀️';
}

var startPage = location.hash.replace('#', '');
if (pageNames[startPage]) {
    showPage(startPage);
}

async function loadUser() {
    var r = await callApi('/auth/me');
    user = r.user;
    byId('userName').textContent = user.name;
    byId('userEmail').textContent = user.email;
    byId('userAvatar').textContent = user.name.charAt(0).toUpperCase();
}

byId('logoutBtn').onclick = async function () {
    try {
        await callApi('/auth/logout', 'POST', {});
    } finally {
        location.href = '/login.html';
    }
};

loadUser().then(loadAll).catch(function () { });
