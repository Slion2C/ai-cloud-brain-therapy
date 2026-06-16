$(function(){
    // 分享到qq，新浪微博，qq空间，微信
    function shareTo(stype,title,url) {
        let shareTitle = title //标题
        let imgUrl = url //图片
        
        //qq空间接口的传参
        if(stype=='qzone'){
            window.open('https://sns.qzone.qq.com/cgi-bin/qzshare/cgi_qzshare_onekey?url='+document.location.href+'?sharesource=qzone&title='+shareTitle+'&pics='+imgUrl+'&summary='+document.querySelector('meta[name="description"]').getAttribute('content'));
        }
        //新浪微博接口的传参
        if(stype=='sina'){
            window.open('http://service.weibo.com/share/share.php?url='+document.location.href+'?sharesource=weibo&title='+shareTitle+'&pic='+imgUrl+'&appkey=70876773');
        }
        //qq好友接口的传参
        if(stype == 'qq'){
            window.open('http://connect.qq.com/widget/shareqq/index.html?url='+document.location.href+'?sharesource=qzone&title='+shareTitle+'&pics='+imgUrl+'&summary='+document.querySelector('meta[name="description"]').getAttribute('content')+'&desc='+shareTitle);
        }
        //生成二维码给微信扫描分享，php生成，也可以用jquery.qrcode.js插件实现二维码生成
       
    }
    // 分享到qq
    $(".shareTo_qq").click(function(){
        shareTo("qq","同济医院新闻公告","http://dev.pannacloud.com/new-tjh/images/news/news_detail_img.png")
    })
    // 分享到新浪微博
    $(".shareTo_sina").click(function(){
        shareTo("sina","同济医院新闻公告","http://dev.pannacloud.com/new-tjh/images/news/news_detail_img.png")
    })
    // 分享到qq空间
    $(".shareTo_qzone").click(function(){
        shareTo("qzone","同济医院新闻公告","http://dev.pannacloud.com/new-tjh/images/news/news_detail_img.png")
    })
    // 分享到wechat
    $(".shareTo_wechat").click(function(){
        shareTo("wechat","同济医院新闻公告","http://dev.pannacloud.com/new-tjh/images/news/news_detail_img.png")
    })

    $("img").parent("p").css({'text-indent':'0em'})


})