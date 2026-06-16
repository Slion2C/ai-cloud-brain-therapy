$(function(){

    // 屏幕适应
    // 页面resize事件
    $(window).on('resize', function () {
        var width = $(window).width()
        var height = $(window).height()
        console.log(width,height)
        // .main的宽度限制，ie下max-width实现
        if (width < 1200) {
            $('.container').width(1200)
        }else if(width >1920){
            $('.container').width(1920)
        }else {
            $('.container').width(width)
        }
        // 高度变化时首页图片的改变
    }).scrollTop(0);
    
    // 置顶
    $("#isTop").click(function() {
        $("html,body").animate({scrollTop:0}, 500);
    }); 
    
    // 头部导航切换
    $("#navbar .nav-menu").on("mouseover",function (){
        var index = $(this).index();
        $(this).addClass("nav-b").siblings().removeClass("nav-b");
    });
    
    // 临床科室切换
    // $('.tabHeader span').on("mouseenter", function () {
    //     var i = $(this).index();
    //     $(this).animate({
    //         height: '120px',
    //         marginTop: '30px',
    //         lineHeight: '15px',
    //     }, 300).addClass('active').siblings().removeClass('active').css({
    //         height: '75px',
    //         marginTop: '75px',
    //         lineHeight: '75px',
    //     })
    //     $(".tab-list").eq(i).addClass('currents').siblings().removeClass('currents');
    //     $('.tabHeader img').css("display", "none");
    //     $('.tabHeader img').eq(i).css("display", "block");
    // });
    
    /* modify 2019.11.1 */
    
    // $(".bar-cont>li").eq(0).on("mouseover",function(){
    //     $(".phone-code").css("display","block")
    // }).on("mouseout",function(){
    //     $(".phone-code").css("display","none")
    // })
    // $(".bar-cont>li").eq(1).on("mouseover",function(){
    //     $(".wenj-code").css("display","block")
    // }).on("mouseout",function(){
    //     $(".wenj-code").css("display","none")
    // })
    // $(".bar-cont>li").eq(2).on("mouseover",function(){
    //     $(".wchat-code").css("display","block")
    // }).on("mouseout",function(){
    //     $(".wchat-code").css("display","none")
    // })
    
    $(".bar-cont>li").eq(0).on("mouseover",function(){
        $(".phone-code").css("display","block")
        console.log(111111)
    }).on("mouseout",function(){
        $(".phone-code").css("display","none")
    })
    $(".bar-cont>li").eq(1).on("mouseover",function(){
        $(".wchat-code").css("display","block")
    }).on("mouseout",function(){
        $(".wchat-code").css("display","none")
    })
    $(".bar-cont>li").eq(2).on("mouseover",function(){
        $(".book-code").css("display","block")
    }).on("mouseout",function(){
        $(".book-code").css("display","none")
    })
    $(".bar-cont>li").eq(3).on("mouseover",function(){
        $(".message-code").css("display","block")
    }).on("mouseout",function(){
        $(".message-code").css("display","none")
    })

})    
