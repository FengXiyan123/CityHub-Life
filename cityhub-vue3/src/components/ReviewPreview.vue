<script setup>
import { ref } from 'vue'
import { StarFilled, ChatSquare, ArrowRight } from '@element-plus/icons-vue'
import HubImage from './HubImage.vue'

defineProps({ shop: Boolean, personal: Boolean })
const expanded = ref(false)
const writing = ref(false)
// 仅供界面展示，示例评价和真实商铺、笔记的统计数据相互独立。
const tags = [
  '味道赞 19',
  '牛肉赞 16',
  '菜品不错 11',
  '回头客 4',
  '分量足 4',
  '停车方便 3',
  '海鲜棒 3',
  '饮品赞 3',
  '朋友聚餐 6'
]
const reviews = [
  {
    author: '叶小乙',
    level: 5,
    score: 4.5,
    body: '用代金券吃了一顿工作餐，菜量很足。靠窗的位置光线好，午休过来很方便。',
    views: 641,
    comments: 5,
    photos: [
      '/imgs/blogs/7/14/4771fefb-1a87-4252-816c-9f7ec41ffa4a.jpg',
      '/imgs/blogs/4/10/2f07e3c9-ddce-482d-9ea7-c21450f8d7cd.jpg'
    ]
  },
  {
    author: '云朵',
    level: 3,
    score: 4.8,
    body: '周末和朋友聚餐，牛肉很嫩，饮品也不错。建议提前订位。',
    views: 326,
    comments: 2
  },
  {
    author: '小鱼',
    level: 2,
    score: 4.6,
    body: '停车方便，服务很周到，下次还会再来。',
    views: 188,
    comments: 1
  }
]
</script>

<template>
  <section class="panel stack reviews">
    <div class="between">
      <h2>{{ personal ? '我的评价' : '网友评价' }}</h2>
      <span class="sample-tag">示例内容</span>
    </div>
    <div v-if="shop" class="row tags">
      <span v-for="tag in tags" :key="tag">{{ tag }}</span>
    </div>
    <article
      v-for="review in reviews.slice(0, expanded ? reviews.length : 1)"
      :key="review.author"
    >
      <div class="row">
        <span class="portrait">{{ personal ? '我' : review.author[0] }}</span>
        <b>{{ personal ? '我' : review.author }}</b>
        <small v-if="!personal">Lv.{{ review.level }}</small>
        <span class="rating"><StarFilled />{{ review.score }} 分</span>
      </div>
      <p>{{ review.body }}</p>
      <div v-if="review.photos" class="row photos">
        <HubImage
          v-for="path in review.photos"
          :key="path"
          :path="path"
          alt="示例评价配图"
        />
      </div>
      <small>浏览 {{ review.views }} · 评论 {{ review.comments }}</small>
    </article>
    <div class="between">
      <button
        class="link row"
        :aria-expanded="expanded"
        @click="expanded = !expanded"
      >
        {{ expanded ? '收起评价' : '查看全部 3 条示例评价' }}<ArrowRight />
      </button>
      <button class="link row" @click="writing = true">
        <ChatSquare />写评价
      </button>
    </div>
    <el-dialog v-model="writing" title="写评价" append-to-body>
      <div class="stack">
        <p class="muted">评价发布暂未开放，当前仅展示示例内容。</p>
        <textarea
          rows="3"
          disabled
          placeholder="分享你的体验"
          aria-label="评价内容"
        />
        <button class="btn" @click="writing = false">返回</button>
      </div>
    </el-dialog>
  </section>
</template>

<style scoped>
.tags {
  flex-wrap: wrap;
}
.tags span,
.portrait {
  background: var(--ch-primary-soft);
  color: var(--ch-primary);
  font-size: 14px;
}
.tags span {
  padding: 4px 8px;
  border-radius: 6px;
}
.portrait {
  width: 36px;
  height: 36px;
  border-radius: 50%;
  display: grid;
  place-items: center;
}
.rating {
  margin-left: auto;
  color: var(--ch-deal);
  font-size: 14px;
}
article {
  border-top: 1px solid var(--ch-divider);
  padding-top: 16px;
  display: grid;
  gap: 10px;
}
.photos img {
  width: clamp(76px, 22vw, 114px);
  aspect-ratio: 1;
  border-radius: 10px;
}
.link {
  font-size: 14px;
  gap: 4px;
}
button[aria-expanded='true'] svg {
  transform: rotate(-90deg);
}
</style>
