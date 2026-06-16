
// 导航切换
$(function(){
    $(".nav-menu").mouseover(function(){
        $(this).children("ul").show();
    });
});
$(function(){
    $(".nav-menu") .mouseout(function(){
        $(this).children("ul").hide();
    });
});

// 功能键进场
$(function(){
    $(window).on('scroll', function () {
        var height = $(window).height();
        // var domH=$('.guide')[0].getBoundingClientRect().top
        var dom=height;
        // console.log(dom);
        if(dom>60){
            // console.log(dom);
            moveIn('.guide_box',0,500,0,0);
            // moveIn('.guide .swiper-wrapper .swiper-slide .item',0,500,150,0);
            // moveIn('.guide .swiper-wrapper .swiper-slide .item',1,500,300,0);
            // moveIn('.guide .swiper-wrapper .swiper-slide .item',2,500,450,0);
            // moveIn('.guide .swiper-wrapper .swiper-slide .item',3,500,600,0);
            // moveIn('.guide .swiper-wrapper .swiper-slide .item',4,500,600,0);
            // moveIn('.guide .swiper-wrapper .swiper-slide .item',5,500,600,0);
            // moveIn('.guide .swiper-wrapper .swiper-slide .item',6,500,600,0);
            // moveIn('.guide .swiper-wrapper .swiper-slide .item',7,500,600,0);
        }
    
    })
})
$(function(){
    $('.swiper-slide .item').on('mouseover',function(){
        $(this).find('.step').css({
            transition: "transform .8s" ,
            transform:'scale(1.1)',
        })       
    }).on('mouseout',function(){
        $(this).find('.step').css({
            transform:'scale(1)',
        })       
    })
})
// $(document).ready(function(){
//     func(xxx)//执行函数
//     });
// 功能键hover事件
// $(function(){
//     $('.operation>ul>li').on('mouseover',function(){
//         var i=$(this).index();
//         // console.log(this)
//         $(this).find('.iconBox1').css({
//             transition: "transform .8s" ,
//             transform:'scale(1.1)'
//         })       
//     }).on('mouseout',function(){
//         var i=$(this).index();
//         // console.log(this)
//         $(this).find('.iconBox1').css({
//             transform:'scale(1)',
//         })       
//     })
// })
// 新闻进场
// $(function(){
//     $(window).on('scroll', function () {
//         var height = $(window).height();
//         var domH=$('.content>.title')[0].getBoundingClientRect().top;
//         var dom=height-domH;
//         // console.log(dom);
//         if(dom>40){
//             moveIn('.title',0,500,0,0);
//         }
    
//     })
// })
// $(function(){
//     $(window).on('scroll', function () {
//         var height = $(window).height();
//         var domH=$('.content .contentImg')[0].getBoundingClientRect().top;
//         var dom=height-domH;
//         // console.log(dom);
//         if(dom>60){
//             moveIn('.contentImg',0,500,0,0);
//         }
    
//     })
// })
// $(function(){
//     $(window).on('scroll', function () {
//         var height = $(window).height();
//         var dom1H=$('.text .tBox img')[0].getBoundingClientRect().top;
//         var dom1=height-dom1H;
//         // console.log($('.text .tBox>img'))
//         // console.log(dom);
//         if(dom1>80){
//             moveIn('.text .tBox img',0,500,0,0);
//             moveIn('.text .tBox img',1,500,100,0);
//             moveIn('.text .tBox img',2,500,200,0);
//         }
//         var dom2H=$('.text .tBox>p')[0].getBoundingClientRect().top;
//         var dom2=height-dom2H;
//         if(dom2>80){
//             moveIn('.text .tBox>p',0,500,0,0);
//             moveIn('.text .tBox>p',1,500,100,0);
//             moveIn('.text .tBox>p',2,500,200,0);
//             moveIn('.text .tBox>ul',0,500,300,0);
//             moveIn('.text .tBox>ul',1,500,400,0);
//             moveIn('.text .tBox>ul',2,500,500,0);
            
//         }
    
//     })
// })
// 新闻hover事件
// $(function(){
//     $('.text>.tBox img').on('mouseover',function(){
//         console.log(this)
//         $(this).css({
//             transition: "transform .8s" ,
//             transform:'scale(1.1)'
//         })
//     }).on('mouseout',function(){
//             $(this).css({
//                 transition: "transform .8s" ,
//                 transform:'scale(1)'
//             })
//     })
//     $('.text>.tBox p,.text>.tBox li').on('mouseover',function(){
//         console.log(this)
//         $(this).css({
//             color:'#4b9a7b',
//             cursor: 'pointer'
//         })       
//     }).on('mouseout',function(){
//             $(this).css({
//                 color:'#747474',
//             })       
//     })
// })
// 临床进场
$(function(){
    $(window).on('scroll', function (){ 
        var height = $(window).height();
        var domH=$('.clinicContainer')[0].getBoundingClientRect().top;
        var dom=height-domH;
        // console.log($('.text .tBox>img'))
        // console.log(dom);
        if(dom>80){
            moveIn('.clinicContainer>img',0,500,0,0);
            // $('.clinicContainer>img').eq(0).animate({
            //     opacity:1,
            //     top:0, 
            //     left:'-360px',
            // },1200)
        }
    
    })
})
// tad切换
$(function(){
    $('.clinicTab').on("mouseover",".tabHeader>span",function(e){
        var wW=$(window).width()
        console.log(wW)
        var i= $(this).index();
        if (wW>768) {
            // console.log('00000',i,e)
            $('.tabHeader img').eq(i).css("display","none");
            $(this).css("line-height","15px").stop().animate({
                height:'120px',
                marginTop:'30px',
                cursor: 'pointer',
            },200).addClass('active').siblings().css("line-height","75px").stop().animate({
                            height:'75px',
                            marginTop:'75px',
                        },10).removeClass('active').children('img').hide();
            $('.tabHeader img').eq(i).css("display","block");
            $('.tabContent .li .tab-cont').eq(i).show().siblings().hide();
        }
    });
    $('.clinicTab').on("touchstart",".tabHeader>span",function(e){
        var wW=$(window).width()
        console.log(wW)
        var i= $(this).index();
        if (wW<=768) {
            // console.log('00000',i,e)
            $('.tabHeader img').eq(i).css("display","none");
            $(this).addClass('active').siblings().removeClass('active').children('img').hide();
            $('.tabHeader img').eq(i).css("display","block");
            $('.tabContent .li .tab-cont').eq(i).show().siblings().hide();
        }
    });
})

// tab进场
$(function(){
    $(window).on('scroll', function () {
        var height = $(window).height();
        var domH=$('.clinicTab')[0].getBoundingClientRect().top;
        var dom=height-domH;
        // console.log(dom);
        if(dom>60){
            moveIn('.clinicTab',0,500,0,"10px");
        }   
    })
})
// $(function(){
//     $(window).on('scroll', function () {
//         var height = $(window).height();
//         var domH=$('.imgBox3>ul')[0].getBoundingClientRect().top;
//         var dom=height-domH;
//         // console.log(dom);
//         if(dom>60){
//             moveIn('.imgBox3>ul>li',0,500,0,0);
//             moveIn('.imgBox3>ul>li',1,500,100,0);
//             moveIn('.imgBox3>ul>li',2,500,200,0);
//             moveIn('.imgBox3>ul>li',3,500,300,0);
//             moveIn('.imgBox3>ul>li',4,500,400,0);
//         }   
//     })
// })

// 院区切换
// $(function(){
//     $('.footerTitle>span').on('click',function(){
//         var j= $(this).index();
//         console.log(j);
//         $('.footerTitle>span').children('span').removeClass('titleActive');
//         $(this).children('span').addClass('titleActive');
//         $('.imgBox3>img').css("display","none");
//         $('.imgBox3>img').eq(j).fadeIn(1000);
//     })
// })

// 院区功能键
// $(function(){
//     $('.imgBox3 ul>li').on('mouseover',function(){
//         console.log(this)
//         $(this).css({
//             transition: "transform .8s" ,
//             transform:'scale(1.1)',
//             cursor:"pointer"
//         })
//     }).on('mouseout',function(){
//             $(this).css({
//                 transition: "transform .8s" ,
//                 transform:'scale(1)'
//             })
//     })
// })
// 渐进动效
function moveIn(obj,num,time,time2,top){
    $(obj).eq(num).delay(time2).animate({
        opacity:1,
        top:top, 
        paddingTop:0,
    },time);
    // console.log(num)
}

