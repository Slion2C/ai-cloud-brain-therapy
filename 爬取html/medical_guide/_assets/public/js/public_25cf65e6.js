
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
        var domH=$('.operation ul')[0].getBoundingClientRect().top
        var dom=height-domH;
        if(dom>40){
            console.log(dom);
            moveIn('.operation ul li',0,500,0,0);
            moveIn('.operation ul li',1,500,150,0);
            moveIn('.operation ul li',2,500,300,0);
            moveIn('.operation ul li',3,500,450,0);
            moveIn('.operation ul li',4,500,600,0);
        }
    })
})
// $(document).ready(function(){
//     func(xxx)//执行函数
//     });
// 功能键hover事件
$(function(){
    $('.operation>ul>li').on('mouseover',function(){
        var i=$(this).index();
        // console.log(this)
        $(this).find('.iconBox1').css({
            transition: "transform .8s" ,
            transform:'scale(1.1)'
        })       
    }).on('mouseout',function(){
        var i=$(this).index();
        // console.log(this)
        $(this).find('.iconBox1').css({
            transform:'scale(1)',
        })       
    })
})
// 新闻进场
$(function(){  
    $(window).on('scroll', function () {
        var height = $(window).height();
        
        var domH=$('.content>.title')[0].getBoundingClientRect().top;
        var dom=height-domH;
        // console.log(dom);
        if(dom>40){
            moveIn('.title',0,500,0,0);
        }
    
    })
})
$(function(){
    $(window).on('scroll', function () {
        var height = $(window).height();
        var domH=$('.content .contentImg')[0].getBoundingClientRect().top;
        var dom=height-domH;
        // console.log(dom);
        if(dom>60){
            moveIn('.contentImg',0,500,0,0);
        }
    
    })
})
$(function(){
    $(window).on('scroll', function () {
        var height = $(window).height();
        var dom1H=$('.text .tBox img')[0].getBoundingClientRect().top;
        var dom1=height-dom1H;
        // console.log($('.text .tBox>img'))
        // console.log(dom);
        if(dom1>80){
            moveIn('.text .tBox img',0,500,0,0);
            moveIn('.text .tBox img',1,500,100,0);
            moveIn('.text .tBox img',2,500,200,0);
            moveIn('.text .tBox>p',0,500,0,0);
            moveIn('.text .tBox>p',1,500,100,0);
            moveIn('.text .tBox>p',2,500,200,0);
     
        }
        
    })
})
// 栏目hover事件
$(function(){
    $('.swiper-b .item').on('mouseover',function(){
        var index=$(this).attr('value');
        var src_act = 'images/publicimg/icon'+index+'_active.png'
        $(this).children().eq(0).show();
        $(this).children().eq(1).css({
            transition: "transform .8s" ,
            transform:'scale(1.2)'
        });
        $(this).children().eq(1).attr('src',src_act);
        $(this).children().eq(2).attr('src','images/publicimg/line_active.png');
        $(this).children().eq(3).removeClass('hidden2').css({
            transition: "transform 1s" ,
        });
        $(this).find('p').css({'color':'#fff'});
        $(this).find('.itemtext3').hide().css({'color':'#4b9a7b'});
    }).on('mouseout',function(){
        var index=$(this).attr('value');
        var src = 'images/publicimg/icon'+index+'.png'
        $(this).children().eq(0).hide();
        $(this).children().eq(1).css({
            transition: "transform .8s" ,
            transform:'scale(1)'
        });
        $(this).children().eq(1).attr('src',src);
        $(this).children().eq(2).attr('src','images/publicimg/line.png');
        $(this).children().eq(3).addClass('hidden2').css({
            transition: "transform 0s" ,
        });;
        $(this).find('p').css({'color':'#333333'});
        $(this).find('.itemtext3').show().css({'color':'#4b9a7b'});
    })
})
// 新闻hover事件
$(function(){
    $('.text>.tBox img').on('mouseover',function(){
        console.log(this)
        $(this).css({
            transition: "transform .8s" ,
            transform:'scale(1.1)'
        })
    }).on('mouseout',function(){
            $(this).css({
                transition: "transform .8s" ,
                transform:'scale(1)'
            })
    })
    $('.text>.tBox p,.text>.tBox li a').on('mouseover',function(){
        console.log(this)
    if(!$(this).attr("style")){
        $(this).css({
            color:'#4b9a7b',
            cursor: 'pointer'
        })}   
    }).on('mouseout',function(){
         if($(this).attr("style").indexOf("cursor")>0){
            $(this).removeAttr("style","")}
    })
})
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
        }
    
    })
})
// tad切换
$(function(){
    $('.clinicTab').on("mouseover",".tabHeader>span",function(e){
        var i= $(this).index();
        var num=i+1;
        console.log('00000',i)
        $('.tabsbg').hide();
        $('.tabsbg').eq(i).show();
        for(var j=0;j<=2;j++){
            $('.tabslogo').eq(j).attr('src','images/publicimg/logo'+(j+1)+'.png')
        }
        $('.tabslogo').eq(i).attr('src','images/publicimg/logo'+num+'_active.png')
        $('.tabslogo').eq(i).css({
            transition: "transform .8s" ,
            transform:'scale(1.1)'
        })
    });
    $('.clinicTab').on("touchstart",".tabHeader>span",function(e){
        var i= $(this).index();
        var num=i+1;
        console.log('00000',i)
        $('.tabsbg').hide();
        $('.tabsbg').eq(i).show();
        for(var j=0;j<=2;j++){
            $('.tabslogo').eq(j).attr('src','images/publicimg/logo'+(j+1)+'.png')
        }
        $('.tabslogo').eq(i).attr('src','images/publicimg/logo'+num+'_active.png')
        $('.tabslogo').eq(i).css({
            transition: "transform .8s" ,
            transform:'scale(1.1)'
        })
    });
    $('.clinicTab').on("mouseout",".tabHeader>span",function(e){
        var i= $(this).index();
        $('.tabslogo').eq(i).css({
            transition: "transform .8s" ,
            transform:'scale(1)'
        })
    });
    $('.clinicTab').on("mouseout",".tabHeader>span",function(e){
        var i= $(this).index();
        $('.tabslogo').eq(i).css({
            transition: "transform .8s" ,
            transform:'scale(1)'
        })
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
            moveIn('.clinicTab',0,500,0,"0px");
        }   
    })
})
$(function(){
    $(window).on('scroll', function () {
        var height = $(window).height();
        var domH=$('.imgBox3>ul')[0].getBoundingClientRect().top;
        var dom=height-domH;
        // console.log(dom);
        if(dom>60){
            moveIn('.imgBox3>ul>li',0,500,0,0);
            moveIn('.imgBox3>ul>li',1,500,100,0);
            moveIn('.imgBox3>ul>li',2,500,200,0);
            moveIn('.imgBox3>ul>li',3,500,300,0);
            moveIn('.imgBox3>ul>li',4,500,400,0);
        }   
    })
})

// 院区切换
$(function(){
    $('.footerTitle>span').on('click',function(){
        var j= $(this).index();
        console.log(j);
        $('.footerTitle>span').children('span').removeClass('titleActive');
        $(this).children('span').addClass('titleActive');
        $('.imgBox3>img').css("display","none");
        $('.imgBox3>img').eq(j).fadeIn(1000);
    })
})

// 院区功能键
$(function(){
    $('.imgBox3 ul>li').on('mouseover',function(){
        console.log(this)
        $(this).css({
            transition: "transform .8s" ,
            transform:'scale(1.1)',
            cursor:"pointer"
        })
    }).on('mouseout',function(){
            $(this).css({
                transition: "transform .8s" ,
                transform:'scale(1)'
            })
    })
})

$(function(){
    $('.education .item').on('mouseover',function(){
        var j= $(this).attr("index");
        $(this).children().css({
            transition: "transform .8s" ,
            transform:'scale(1.1)',
            cursor:"pointer"
        })
        $('.edubg').hide()
        $(this).children().eq(0).show()
        $(this).children().eq(1).attr('src','images/publicimg/edu_icon'+j+'_active.png')
        $(this).children().addClass('active')
    }).on('mouseout',function(){
        var j= $(this).attr("index");
        $(this).children().css({
            transition: "transform .8s" ,
            transform:'scale(1)'
        })
        $('.edubg').hide()
        $(this).children().eq(1).attr('src','images/publicimg/edu_icon'+j+'.png')
        $(this).children().removeClass('active')
    })
})

// $(function(){
//     $('.education .item').on('mouseover',function(){
//         var j= $(this).index();
//         $(this).children().css({
//             transition: "transform .8s" ,
//             transform:'scale(1.1)',
//             cursor:"pointer"
//         })
//     }).on('mouseout',function(){
//         var j= $(this).index();
//         $(this).children().css({
//             transition: "transform .8s" ,
//             transform:'scale(1)'
//         })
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

