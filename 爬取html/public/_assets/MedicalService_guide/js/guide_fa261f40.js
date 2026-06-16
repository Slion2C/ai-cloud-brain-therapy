$(function () {
  var clientData = []
  var currentId = 0
  var fontData = []
  //var childcode=['210425','210405','21020608','21020205','210804','211504','213702']
  var childcode = ['210425', '21020608', '213605', '21021605', '210804', '213702', '211504', '210422', '21020205', '210405', '210406']
  var showdetail = false;//显示光谷儿童医院详情
  var arr1 = []//非儿童
  var arr2 = []//儿童
  function setFont(fontData) {
    $('.letterBox li').each(function (index, item) {
      if ($(item).html() !== '全部' && fontData.indexOf($(item).html()) === -1) {
        $(item).hide()
      } else {
        $(item).show()
      }
    })
  }



  function setClient(id, arr, type) {
    var items = ''
    fontData = []
    if (id == 1) {
      if (showdetail) {
        items = '<li><a class="back_btn" style="cursor:pointer;">返回上一级</a></li>'
      } else {
        if (type != 'search') {
          var specialItem = arr1.find(item => item.belongcliniccode=== '211212');

          if (specialItem) {
           
            items = `<li style="width:calc(50% - 15px)"><a class="detail_btn" style="width:100%;cursor:pointer;font-weight:bold;text-align:center">光谷同济儿童医院</a></li> <li style="width:calc(50% - 15px)"><a  style="width:100%;cursor:pointer;font-weight:bold;text-align:center" href="./guide_arrange.html?Hospital=${id}&BelongClinicCode=${specialItem.belongcliniccode}&showtext=光谷院区-${specialItem.belongclinicname}">${specialItem.belongclinicname}</a></li>`;
          } else {
            items = '<li style="width:calc(100% - 15px)"><a class="detail_btn" style="width:100%;cursor:pointer;font-weight:bold;text-align:center">光谷同济儿童医院</a></li>';
          }



        }
      }
    }
    for (var i = 0; i < arr.length; i++) {
      console.log("typeof id is", typeof id)
      var yuanqu = +id ? (id == 1 ? "光谷院区" : (id == 2 ? "中法新城院区" : "同济军山医院")) : "汉口院区";


if(yuanqu != 1 && arr[i].belongcliniccode !='211212'){
      items += '<li><a href="./guide_arrange.html?Hospital=' + id + '&BelongClinicCode=' + arr[i].belongcliniccode + '&showtext=' + yuanqu + '-' + arr[i].belongclinicname + '">' + arr[i].belongclinicname + '</a></li>'
      if (fontData.indexOf(arr[i].first) === -1) {
        fontData.push(arr[i].first)
      }
        }
    }
    $('.departmentContainer').empty().append(items)
  }



  $('.departmentContainer').on('click', '.detail_btn', function () {
    showdetail = true;
    setClient(1, arr2)
    $('.letterBox').children().removeClass('current').first().addClass('current')
    setFont(fontData)
  })


  $('.departmentContainer').on('click', '.back_btn', function () {
    showdetail = false;
    setClient(1, arr1)
    $('.letterBox').children().removeClass('current').first().addClass('current')
    setFont(fontData)
  })


  function getClient(id) {
    $.ajax({
      url: '/api/v1/tjhsite/GetDept?Hospital=' + id + '',
      method: 'post',
      dataType: 'json',
      success: function (res) {
        console.log(res)
        if (res.code === 1) {
          clientData = res.data.filter(item => {return (item.belongcliniccode !== '110509')})
          if (id == 1) {
            arr1 = []
            arr2 = []
            for (var i = 0; i < clientData.length; i++) {
              if (childcode.indexOf(clientData[i].belongcliniccode) == -1) {
                arr1.push(clientData[i])
              } else {
                arr2.push(clientData[i])
              }
            }
            setClient(id, arr1)
          } else {
            setClient(id, clientData)
          }
          $('.letterBox').children().removeClass('current').first().addClass('current')
          setFont(fontData)
        } else {
          alert(res.msg)
        }
      }
    })
  }



  var swipericon = new Swiper('.swiper_type', {
    slidesPerView: 'auto',
    mode: 'horizontal',
  });
  // swiper向前
  $(".swp_prev").click(function () {
    swipericon.swipePrev()
  })
  // swiper后
  $(".swp_next").click(function () {
    swipericon.swipeNext()
  })
  // 选择院区
  $(".selectContainer .options li").click(function (e) {
    // console.log(e)
    // console.log($(this).attr('data-id'))
    // var id = e.currentTarget.dataset.id
    var id = $(this).attr('data-id')
    currentId = id;
    $(this).addClass("current").siblings().removeClass("current");
    showdetail = false;
    getClient(id)
  })
  // 选择字母
  $(".letterBox li").click(function (e) {
    var font = $(e.currentTarget).html()
    console.log(font)
    $(this).addClass("current").siblings().removeClass("current")
    if (font === '全部') {
      if (currentId == 1) {
        if (showdetail) {
          setClient(currentId, arr2)
        } else {
          setClient(currentId, arr1)
        }
      } else {
        setClient(currentId, clientData)
      }

    } else {
      var arr = []
      if (currentId == 1) {
        if (showdetail) {
          arr2.forEach(function (item) {
            if (item.first === font) {
              arr.push(item)
            }
          })
        } else {
          arr1.forEach(function (item) {
            if (item.first === font) {
              arr.push(item)
            }
          })
        }
        setClient(currentId, arr, 'search')
      } else {
        clientData.forEach(function (item) {
          if (item.first === font) {
            arr.push(item)
          }
        })
        setClient(currentId, arr)
      }

    }
  })
  var id = getParam('id')
  console.log(id, 'id')
  if (id == '') {
    getClient(0)
  } else {
    getClient(id)
  }
  $(".selectContainer .options li").eq(id).click()
  // 获取页面参数
  function getParam(param) {
    var r = window.location.search.substr(1).match(new RegExp(`(^|&)${param}=([^&]*)(&|$)`))
    return r === null ? '' : decodeURI(r[2])
  }

  // 点击搜索按钮
  $(".searchBox div").click(function () {
    var val = $(this).siblings().val();
    console.log(val, "111");
    if (val == '') {
      alert('请输入搜索内容')
    } else {
      window.open('/search.html?word=' + val + '', '_blank')
    }
    // $.ajax({
    //     url:"",
    //     contentType:"application/x-www-form-urlencoded",
    //     dataType:"json",
    //     data:{},
    //     type:"POST",
    //     success: function(data) {

    //var data = {
    // Data: [0, 1, 2, 3, 4, 5]
    //}
    //var str = "";
    //data.Data.forEach(item => {
    //str += '<li><a href="#">心血管内科门诊</a></li>'
    //})
    //$(".departmentContainer").html(str)
    //     },
    //     error: function() {

    //     }
    // })
  })
})

