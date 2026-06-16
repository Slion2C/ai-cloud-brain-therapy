$(function () {
  // $("#head-search-form").on("submit", function (e) {
  //   e.preventDefault();
  //   // 顶部搜索提交
  //   var value = $("#head-search").val(); // 要搜索的值
  // });

  // 移动端menu:s
  $(document).ready(function () {
    var wWidth = $(window).width();
    if (wWidth <= 1366) {
      console.log("mobile_header小于1366");
      
      function showHidden(obj) {
        if (obj.css("display") == "block") {
          obj.hide();
          // $(".head-top").css("position", "static");
          $(".head-nav").stop(true,false).fadeOut();
        } else {
          obj.show();
          // $(".head-top").css("position", "fixed");
          $(".head-nav").stop(true,false).fadeIn();
        }
      }
      $(document).delegate('.nav-sub', 'click', function(event) {
        $(".mobile-menu-btn a").click()
      });
      // 移动端导航开关
      $(document).delegate('.mobile-menu-btn a', 'click', function(event) {
      // $(".mobile-menu-btn a").on("click", function (event) {
        // $('.nav-content').toggleClass('showNav hideNav').removeClass('hidden');
        $(this).toggleClass("mobile-menu-close");

        var chBtn = $(".mobile-menu .ch");
        var searchBtn = $(".mobile-menu .searchBtn");

        showHidden(chBtn);
        showHidden(searchBtn);
        event.stopPropagation();
      });

      // 移动端导航list按钮开关
      $(document).delegate('.nav-item .nav-name', 'click', function(e) {
        // $(this).toggleClass('cur');
        // $(this).parent().siblings().children('.nav-child').hide()
        // $(this).parent().siblings().children('.nav-name').removeClass('cur')
        // if ($(this).parent().attr('data-index')>=8) {
        //   var scrollh=$(".head-nav-wrapper")[0].scrollHeight;
        //   $(".head-nav-wrapper").scrollTop(scrollh);
        // }
        // if($(this).parent().attr('data-index')<=6){
        //   $(".head-nav-wrapper").scrollTop(0);
        // }
        // if ($(this).hasClass('cur')) {
        //   if($(this).parent().children('.nav-child').children().length!=0){
        //     $(this).parent().children('.nav-child').show()
        //   }
        // }else{
        //   $(this).parent().children('.nav-child').hide()
        // }
      })
      $(document).delegate('.nav-item .more_btn', 'click', function(e) {
        $(this).parent().children('.nav-name').toggleClass('cur');
        $(this).parent().siblings().children('.nav-child').hide()
        $(this).parent().siblings().children('.nav-name').removeClass('cur')
        if ($(this).parent().attr('data-index')>=8) {
          var scrollh=$(".head-nav-wrapper")[0].scrollHeight;
          $(".head-nav-wrapper").scrollTop(scrollh);
        }
        if($(this).parent().attr('data-index')<=6){
          $(".head-nav-wrapper").scrollTop(0);
        }
        if ($(this).parent().children('.nav-name').hasClass('cur')) {
          if($(this).parent().children('.nav-child').children().length!=0){
            $(this).parent().children('.nav-child').show()
          }
        }else{
          $(this).parent().children('.nav-child').hide()
        }
      })
      //移动端底部菜单
      $(document).delegate('.mobile_footer_btn', 'click', function(event) {
        if ($(this).children('.mobile_footer_second_wrap').hasClass('show_mobile_menu')) {
          $(this).children('.mobile_footer_more_btn').html('+')
          $(this).siblings().children('.mobile_footer_more_btn').html('+')
          $(this).children('.mobile_footer_second_wrap').removeClass('show_mobile_menu')
          $(this).siblings().children('.mobile_footer_second_wrap').removeClass('show_mobile_menu')
        }else{
          $(this).children('.mobile_footer_more_btn').html('-')
          $(this).siblings().children('.mobile_footer_more_btn').html('+')
          $(this).children('.mobile_footer_second_wrap').addClass('show_mobile_menu')
          $(this).siblings().children('.mobile_footer_second_wrap').removeClass('show_mobile_menu') 
        }
        
      });

      $('.mobile-language-btn span').click(function(){
        $('.mobile-language-menu').css('display','block')
      })
      $('.mobile-language-menu a').click(function(){
        $('.mobile-language-menu').css('display','none')
      })
      // $('.nav-item a').click(function (event) {
      //   console.log($(this))
      //   event.preventDefault();
      //   // console.log($(this).siblings('.nav-child'))
      //   console.log($(this))
      //   $(this).toggleClass('cur');
      //   if ($(this).hasClass('cur')) {
      //     $(this).children('.nav-child').show()
      //   }else{
      //     $(this).children('.nav-child').hide()
      //   }
      //   $(this).siblings('.nav-child').stop(true,false).slideToggle("fast");
      //   event.stopPropagation();
      // });
      // 移动端搜索
      $(".mobile-menu .searchBtn").click(function (event) {
        $(".mobile-head-searchBoxBg,.mobile-head-searchBtn").remove();
        $(".head-menu").prepend("<div class='mobile-head-searchBoxBg'></div>");
        $(".head-search").append("<a class='mobile-head-searchBtn' href='javascript:;'></a>");
        $(".head-search").show();

        event.stopPropagation();
      });

      $('.head-search').on('click','.mobile-head-searchBtn',function(){
        var searchkey=$('#mobile-head-search').val();
        if (searchkey=='') {
          alert('请输入您要搜索的内容')
        }else{
          window.open('https://www.tjh.com.cn/search.html?word='+searchkey+'', '_blank')
             
        }
      })
      
      // 关闭搜索
      $(".head-menu").on("click",".mobile-head-searchBoxBg",function (event) {
        console.log("asdasd");
        $(".mobile-head-searchBoxBg,.head-search").fadeOut();
        event.stopPropagation();
      });

    } else {
      console.log("mobile_header大于1366");
    }
  });
  // 移动端menu:e
});


