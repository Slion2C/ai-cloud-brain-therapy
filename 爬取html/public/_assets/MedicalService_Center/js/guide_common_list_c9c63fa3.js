$(function(){
    var swipericon = new Swiper('.swiper_type', {
        slidesPerView: 'auto',
        mode : 'horizontal',
    });

    // swiper向前
    $(".swp_prev").click(function(){
        swipericon.swipePrev()
    })
    // swiper后
    $(".swp_next").click(function(){
        swipericon.swipeNext()
    })











})