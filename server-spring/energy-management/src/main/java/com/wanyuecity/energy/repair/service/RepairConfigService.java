package com.wanyuecity.energy.repair.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.wanyuecity.energy.core.BizException;
import com.wanyuecity.energy.repair.entity.RepairCustomLocation;
import com.wanyuecity.energy.repair.entity.RepairKeywordDict;
import com.wanyuecity.energy.repair.entity.RepairVideoRule;
import com.wanyuecity.energy.repair.mapper.RepairCustomLocationMapper;
import com.wanyuecity.energy.repair.mapper.RepairKeywordDictMapper;
import com.wanyuecity.energy.repair.mapper.RepairVideoRuleMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

/** 报修配置：教学视频规则、关键词词典、自定义位置。 */
@Service
@RequiredArgsConstructor
public class RepairConfigService {

    private final RepairVideoRuleMapper videoRuleMapper;
    private final RepairKeywordDictMapper keywordDictMapper;
    private final RepairCustomLocationMapper customLocationMapper;
    private final JdbcTemplate jdbc;

    /** 通用入口选项：楼层（取自铺位）+ 启用的自定义位置。 */
    public Map<String, Object> entryOptions() {
        List<String> floors = jdbc.queryForList(
                "SELECT DISTINCT floor_name FROM stall WHERE status<>'DECOMMISSIONED' AND floor_name IS NOT NULL AND floor_name<>'' ORDER BY floor_name",
                String.class);
        List<RepairCustomLocation> locations = customLocationMapper.selectList(
                new QueryWrapper<RepairCustomLocation>().eq("enabled", 1).orderByAsc("sort").orderByDesc("id"));
        return Map.of("floors", floors, "locations", locations);
    }

    // ============ 教学视频规则 ============

    public List<RepairVideoRule> listVideoRules() {
        return videoRuleMapper.selectList(new QueryWrapper<RepairVideoRule>()
                .orderByAsc("sort").orderByDesc("id"));
    }

    @Transactional
    public RepairVideoRule saveVideoRule(RepairVideoRule rule) {
        if (rule.getKeyword() == null || rule.getKeyword().isBlank()) throw BizException.badRequest("触发关键词不能为空");
        if (rule.getTitle() == null || rule.getTitle().isBlank()) throw BizException.badRequest("视频标题不能为空");
        if (rule.getVideoUrl() == null || rule.getVideoUrl().isBlank()) throw BizException.badRequest("视频地址不能为空");
        if (rule.getDangerLevel() == null || rule.getDangerLevel().isBlank()) rule.setDangerLevel("NORMAL");
        if (rule.getSort() == null) rule.setSort(0);
        if (rule.getEnabled() == null) rule.setEnabled(1);
        if (rule.getId() == null) {
            videoRuleMapper.insert(rule);
        } else {
            videoRuleMapper.updateById(rule);
        }
        return videoRuleMapper.selectById(rule.getId());
    }

    @Transactional
    public void deleteVideoRule(Long id) {
        videoRuleMapper.deleteById(id);
    }

    // ============ 关键词词典 ============

    public List<RepairKeywordDict> listKeywords() {
        return keywordDictMapper.selectList(new QueryWrapper<RepairKeywordDict>()
                .orderByDesc("danger_flag").orderByDesc("hit_count").orderByAsc("id"));
    }

    @Transactional
    public RepairKeywordDict saveKeyword(RepairKeywordDict dict) {
        if (dict.getKeyword() == null || dict.getKeyword().isBlank()) throw BizException.badRequest("关键词不能为空");
        QueryWrapper<RepairKeywordDict> dup = new QueryWrapper<RepairKeywordDict>().eq("keyword", dict.getKeyword().trim());
        if (dict.getId() != null) dup.ne("id", dict.getId());
        if (keywordDictMapper.selectCount(dup) > 0) throw BizException.badRequest("关键词已存在：" + dict.getKeyword());
        if (dict.getDangerFlag() == null) dict.setDangerFlag(0);
        if (dict.getStatus() == null || dict.getStatus().isBlank()) dict.setStatus("ACTIVE");
        if (dict.getHitCount() == null) dict.setHitCount(0);
        if (dict.getId() == null) {
            keywordDictMapper.insert(dict);
        } else {
            keywordDictMapper.updateById(dict);
        }
        return keywordDictMapper.selectById(dict.getId());
    }

    @Transactional
    public void deleteKeyword(Long id) {
        keywordDictMapper.deleteById(id);
    }

    // ============ 视频自助解决反馈 ============

    /** 记录报修人对教学视频的反馈：是否通过视频解决了问题。 */
    @Transactional
    public void recordVideoFeedback(Long videoRuleId, boolean solved) {
        if (videoRuleId == null) throw BizException.badRequest("videoRuleId 不能为空");
        jdbc.update("INSERT INTO repair_video_feedback(video_rule_id, solved) VALUES(?, ?)",
                videoRuleId, solved ? 1 : 0);
    }

    // ============ 自定义位置 ============

    public List<RepairCustomLocation> listLocations() {
        return customLocationMapper.selectList(new QueryWrapper<RepairCustomLocation>()
                .orderByAsc("sort").orderByDesc("id"));
    }

    @Transactional
    public RepairCustomLocation saveLocation(RepairCustomLocation location) {
        if (location.getName() == null || location.getName().isBlank()) throw BizException.badRequest("位置名称不能为空");
        if (location.getSort() == null) location.setSort(0);
        if (location.getEnabled() == null) location.setEnabled(1);
        if (location.getId() == null) {
            customLocationMapper.insert(location);
        } else {
            customLocationMapper.updateById(location);
        }
        return customLocationMapper.selectById(location.getId());
    }

    @Transactional
    public void deleteLocation(Long id) {
        customLocationMapper.deleteById(id);
    }
}
