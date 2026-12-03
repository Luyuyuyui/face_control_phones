const starField = document.querySelector(".sky-stars");
const stars = document.createDocumentFragment();
const columns = 12;
const rows = 8;

// Vary the position within each cell while distributing stars across the sky.
for (let index = 0; index < columns * rows; index++) {
  const star = document.createElement("span");
  const column = index % columns;
  const row = Math.floor(index / columns);
  const left = (column + Math.random()) / columns * 100;
  const top = (row + Math.random()) / rows * 100;
  const duration = 2 + Math.random() * 3.5;
  star.className = "sky-star";
  star.style.left = left.toFixed(2) + "%";
  star.style.top = top.toFixed(2) + "%";
  star.style.setProperty("--size", (1 + Math.random() * 1.6).toFixed(2) + "px");
  star.style.setProperty("--brightness", (0.5 + Math.random() * 0.42).toFixed(2));
  star.style.setProperty("--duration", duration.toFixed(2) + "s");
  star.style.setProperty("--phase", (-Math.random() * duration * 2).toFixed(2) + "s");
  stars.append(star);
}
starField.append(stars);

if ("IntersectionObserver" in window) {
  const hero = starField.closest(".hero");
  const observer = new IntersectionObserver(([entry]) => {
    hero.classList.toggle("hero-out-of-view", !entry.isIntersecting);
  });
  observer.observe(hero);
}
