var nav = document.getElementById('nav');
window.addEventListener('scroll', function () {
    if (window.scrollY > 40) {
        nav.classList.add('scrolled');
    } else {
        nav.classList.remove('scrolled');
    }
});

var words = ['friend', 'helper', 'ally', 'buddy', 'budget coach'];
var wordIndex = 0;
var rotator = document.getElementById('rotator');

setInterval(function () {
    rotator.classList.add('out');
    setTimeout(function () {
        wordIndex = (wordIndex + 1) % words.length;
        rotator.textContent = words[wordIndex];
        rotator.classList.remove('out');
    }, 300);
}, 2600);

function countUp(el) {
    var target = Number(el.dataset.count);
    var prefix = el.dataset.prefix || '';
    var suffix = el.dataset.suffix || '';
    var current = 0;

    if (target === 0) {
        el.innerHTML = prefix + '0' + suffix;
        return;
    }

    var timer = setInterval(function () {
        current = current + Math.ceil(target / 40);
        if (current >= target) {
            current = target;
            clearInterval(timer);
        }
        el.innerHTML = prefix + current + suffix;
    }, 35);
}
document.querySelectorAll('[data-count]').forEach(countUp);

var observer = new IntersectionObserver(function (entries) {
    entries.forEach(function (entry) {
        if (entry.isIntersecting) {
            entry.target.classList.add('visible');
        }
    });
}, { threshold: 0.18 });

document.querySelectorAll('.reveal').forEach(function (el) {
    observer.observe(el);
});

var heroArt = document.getElementById('heroArt');
document.querySelector('.hero').addEventListener('mousemove', function (e) {
    var x = (e.clientX / window.innerWidth - 0.5) * 16;
    var y = (e.clientY / window.innerHeight - 0.5) * 16;
    heroArt.style.transform = 'translate(' + x + 'px,' + y + 'px)';
});
