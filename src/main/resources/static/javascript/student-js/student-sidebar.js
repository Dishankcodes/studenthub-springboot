// Shared student sidebar behaviour: collapse on desktop, slide-in drawer on mobile.
document.addEventListener("DOMContentLoaded", () => {

    const sidebar = document.getElementById("sidebar");
    const toggle = document.getElementById("toggle"); // desktop
    const mobileToggle = document.getElementById("mobileToggle"); // mobile
    const closeBtn = document.getElementById("closeSidebar");
    const overlay = document.getElementById("overlay");
    const icon = toggle ? toggle.querySelector("i") : null;

    if (window.innerWidth > 768) {
        sidebar.classList.add("collapsed");
    } else {
        sidebar.classList.remove("collapsed");
        sidebar.classList.remove("mobile-show");
    }

    if (toggle) {
        toggle.addEventListener("click", () => {
            if (window.innerWidth > 768) {
                sidebar.classList.toggle("collapsed");

                if (icon) {
                    icon.classList.toggle("bi-chevron-right");
                    icon.classList.toggle("bi-chevron-left");
                }
            }
        });
    }

    if (mobileToggle) {
        mobileToggle.addEventListener("click", () => {
            sidebar.classList.add("mobile-show");
            overlay.classList.add("show");
        });
    }

    function closeSidebar() {
        sidebar.classList.remove("mobile-show");
        overlay.classList.remove("show");
    }

    if (closeBtn) {
        closeBtn.addEventListener("click", closeSidebar);
    }

    if (overlay) {
        overlay.addEventListener("click", closeSidebar);
    }

    document.querySelectorAll(".sidebar a").forEach(link => {
        link.addEventListener("click", () => {
            if (window.innerWidth <= 768) {
                closeSidebar();
            }
        });
    });

});
