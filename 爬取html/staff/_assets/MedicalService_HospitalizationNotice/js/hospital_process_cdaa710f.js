$(function(){


    // $(".exploration_main .menu").height($(".exploration_main").height())
    
    // 点击住院等流程
    $(".exploration_main .menu li").click(function(){
        var cls=$(this).attr("num");
        $(this).addClass("current").siblings().removeClass("current")
        $(".exploration_main .content .li"+cls).show().siblings().hide();
    })



    // $.ajax({
    //     url:"",
    //     contentType:"application/x-www-form-urlencoded",
    //     dataType:"json",
    //     data:{},
    //     type:"POST",
    //     success: function(data) {

    //     },
    //     error: function() {
            
    //     }
    // })

})