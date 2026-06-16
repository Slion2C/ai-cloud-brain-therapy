
$(function(){
  $('.news_detailContent p').filter(function() {  var align = $(this).css('text-align');   return align && align.toLowerCase() === 'center'; }).css('text-indent', '0em')
  $("img").parent("p").css({'text-indent':'0em'})
  $("video").parent("p").css({'text-indent':'0em'})
  $('#head-search').on('keyup', function (e) {
    var keyword=$('#head-search').val();
    if (e.which==13) {
      window.open('https://tjh.com.cn/search.html?word='+keyword+'', '_blank') 
    }
  })
  $('#patient_search').click(function(){  
        
    var keyword=$('#patient_search_key').val();
    if (keyword=='') {
      alert('请输入您要搜索的内容')
    }else{
      window.open('https://tjh.com.cn/search.html?word='+keyword+'', '_blank')
         
    }
  })

  var windowW=$(window).width()
      function setRem(){
      // 假定在750设计稿里面1rem对应100px，则在宽度为wW的手机里面1rem对应的是
      var wW= $(window).width();
  var fontsize=wW*100/750;
  $("html").css({"font-size":fontsize+"px"})
    }
    setRem()
    
    // 屏幕适应
    // 页面resize事件
    $(window).on('resize', function () {
    var width = $(window).width()
    var height = $(window).height()
    // console.log(width,height)
    // .main的宽度限制，ie下max-width实现
    if (width < 1200 && width > 768) {
    $("body").width(1200)
    }else if(width >1920){
    $("body").width(1920)
    }else {
    $("body").width(width)
    }
    // 移动端设置rem
    if(width < 640){
    setRem()
    }
    
    }).scrollTop(0);
  
  if(windowW<640){
    $("meta").eq(1).attr("content",'width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no, shrink-to-fit=no')
      $(".nav-menu").removeClass("nav-b");
    $("#navbar").on("click",".nav-menu>a",function(){
      //console.log($(this).siblings("ul").html())
        if($.trim($(this).siblings("ul").html())!=""){
            e.preventDefault();
            $(this).siblings("ul").slideToggle()
            $(this).parent().toggleClass("nav-b")
          }else{
            $(this).parent().addClass("nav-b")
            $(this).parent().children(".navbar_line").show();
            $(this).parent().siblings().children(".navbar_line").hide();
          }
        })
        
        
        // 友情提示，联系方式，院区地址
        $(".footer_list li").click(function(){
        var index=$(this).attr("index");
      if($(this).hasClass("active")){
        $(this).removeClass("active");
        $(".footer_list_detail li").eq(index).slideUp()
          }else{
          $(".footer_list li").removeClass("active");
        $(this).addClass("active");
        $(".footer_list_detail li").hide()
          $(".footer_list_detail li").eq(index).slideDown()
          }
          })
          }else{
          // 导航切换
            $("#navbar").on("mouseover",".nav-menu",function(){
              var index = $(this).index();
              $(this).addClass("nav-b").siblings().removeClass("nav-b");
              $(this).children(".second-wrap").show();
              $(this).children(".navbar_line").show();
              $(this).siblings().children(".navbar_line").hide();
            });
            $("#navbar").on("mouseenter",".nav-menu",function(){
              var index = $(this).index();
              if($(this).children(".second-wrap").children(".wrap").children(".title").children().hasClass("title_description")||$(this).children(".second-wrap").children(".wrap").children(".title").children("ul").children().length>0){
                $(this).children(".second-wrap").children(".wrap").children(".title").css({"width":"420px"})
              }
              if (!$(this).children(".second-wrap").children(".wrap").children(".second").children().children().hasClass("active")) {
                $(this).children(".second-wrap").children(".wrap").children(".second").children().eq(0).children().addClass("active");
                var lilen=$(this).children(".second-wrap").children(".wrap").children(".third").children().eq(0).children("ul").children().length;
                if (lilen>=8&&lilen<=20) {
                  $(this).children(".second-wrap").children(".wrap").children(".third").children().eq(0).children("ul").children().css({"width":"320px"})
                }
                if (lilen>20&&lilen<=30) {
                  $(this).children(".second-wrap").children(".wrap").children(".third").children().eq(0).children("ul").children().css({"width":"220px"})
                }
                if (lilen>30) {
                  $(this).children(".second-wrap").children(".wrap").children(".third").children().eq(0).children("ul").children().css({"width":"220px"})
                }
                $(this).children(".second-wrap").children(".wrap").children(".third").children().eq(0).show();
              }
            });
            $("#navbar").on("mouseout",".nav-menu",function(){
              $(this).children(".second-wrap").hide();
            });
            $("#navbar").on("mouseover",".second li",function(){
              var index2 = $(this).index();
              $(this).siblings().children().removeClass("active")
              $(this).children().addClass("active");
              $(this).parent().parent().children('.third').children().hide();
              $(this).parent().parent().children('.third').children().eq(index2).show();
              if($(this).parent().parent().children(".title").children().hasClass("title_description")||$(this).parent().parent().children(".title").children("ul").children().length>0){
                $(this).parent().parent().children(".title").css({"width":"420px"})
              }
              var lilen=$(this).parent().parent().children('.third').children().eq(index2).children("ul").children().length;
              if (lilen>=8&&lilen<=20) {
                $(this).parent().parent().children('.third').children().eq(index2).children("ul").children().css({"width":"320px"})
              }
              if (lilen>20&&lilen<=30) {
                $(this).parent().parent().children('.third').children().eq(index2).children("ul").children().css({"width":"220px"})
              }
              if (lilen>30) {
                $(this).parent().parent().children('.third').children().eq(index2).children("ul").children().css({"width":"220px"})
              }
            });
          }             
      // 关闭导航
      $(".haederContainer .header_back").click(function(){
        $(".nav,.header_search,.header_back").hide();
        $(".section,.language_select,.nav_list_select").show();
      })
      // 显示导航
      $(".nav_list_select").click(function(){
      $(".nav,.header_search,.header_back").show();
    $(".section,.language_select,.nav_list_select").hide();
  })
    
    // 右侧导航
    $(".bar-cont>li").eq(0).on("mouseover",function(){
    $(".phone-code").css("display","block")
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
    $('#isTop').hide().click(function(){
    $("html,body").animate({scrollTop:0}, 500);
})
  
 $(window).on('scroll', function () {  
  if (document.documentElement.scrollTop > 0) {
    $('#isTop').show();
  } else {
    $('#isTop').hide();
  }
});
  

  
  
  });
console.log($('#navbar').find('.nav-menu2').length,'length')
$(document).ready(function() { 
    var mg = $(".custom-pagination").width() / 2
        $(".custom-pagination").css({
          "margin-left": -mg,
        })  
}); 













