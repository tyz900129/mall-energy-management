-- 教学视频自助解决反馈：记录报修人是否通过视频解决了问题
CREATE TABLE IF NOT EXISTS repair_video_feedback (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  video_rule_id BIGINT NOT NULL,
  solved TINYINT NOT NULL DEFAULT 0,
  created_at DATETIME(3) DEFAULT CURRENT_TIMESTAMP(3),
  INDEX idx_rule_time (video_rule_id, created_at)
);
