package com.wanyuecity.energy.merchantpower.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.wanyuecity.energy.core.BizException;
import com.wanyuecity.energy.merchant.entity.Merchant;
import com.wanyuecity.energy.merchant.mapper.MerchantMapper;
import com.wanyuecity.energy.merchantpower.service.dto.PowerDeviceImportResult;
import com.wanyuecity.energy.merchantpower.service.dto.PowerDeviceRequest;
import com.wanyuecity.energy.merchantpower.service.dto.PowerDeviceView;
import com.wanyuecity.energy.stall.entity.Stall;
import com.wanyuecity.energy.stall.mapper.StallMapper;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** 商户用电设备 Excel 导入导出。表头顺序与规格文档 §8 一致。 */
@Service
@RequiredArgsConstructor
public class MerchantPowerExcelService {

    private static final String[] HEADERS = {
            "商户代码*", "铺位编码*", "设备名称*", "设备类型", "品牌", "型号",
            "额定功率(kW)", "数量", "检查周期", "最近检查时间", "下次检查时间", "备注"
    };

    private final MerchantPowerDeviceService deviceService;
    private final MerchantMapper merchantMapper;
    private final StallMapper stallMapper;

    public void export(HttpServletResponse response, String keyword, Long merchantId, Long stallId,
                       String deviceType, String status, Boolean dueSoon) throws IOException {
        List<PowerDeviceView> rows = deviceService.listForExport(keyword, merchantId, stallId, deviceType, status, dueSoon);
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("商户用电设备");
            writeHeader(sheet);
            int index = 1;
            for (PowerDeviceView view : rows) {
                Row row = sheet.createRow(index++);
                row.createCell(0).setCellValue(nullSafe(view.getMerchantCode()));
                row.createCell(1).setCellValue(nullSafe(view.getStallCode()));
                row.createCell(2).setCellValue(nullSafe(view.getDeviceName()));
                row.createCell(3).setCellValue(nullSafe(view.getDeviceTypeLabel()));
                row.createCell(4).setCellValue(nullSafe(view.getBrand()));
                row.createCell(5).setCellValue(nullSafe(view.getModel()));
                if (view.getRatedPowerKw() != null) {
                    row.createCell(6).setCellValue(view.getRatedPowerKw().doubleValue());
                }
                row.createCell(7).setCellValue(view.getQuantity() == null ? 1 : view.getQuantity());
                row.createCell(8).setCellValue(nullSafe(view.getCheckCycleLabel()));
                row.createCell(9).setCellValue(nullSafe(view.getLastCheckAt()));
                row.createCell(10).setCellValue(nullSafe(view.getNextCheckAt()));
                row.createCell(11).setCellValue(nullSafe(view.getRemark()));
            }
            for (int i = 0; i < HEADERS.length; i++) {
                sheet.setColumnWidth(i, 18 * 256);
            }
            writeResponse(response, workbook, "商户用电设备台账");
        }
    }

    public void template(HttpServletResponse response) throws IOException {
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("导入模板");
            writeHeader(sheet);
            Row sample = sheet.createRow(1);
            sample.createCell(0).setCellValue("100001");
            sample.createCell(1).setCellValue("A-1F-001");
            sample.createCell(2).setCellValue("双门冷藏柜");
            sample.createCell(3).setCellValue("冷藏冷冻");
            sample.createCell(4).setCellValue("海尔");
            sample.createCell(5).setCellValue("SC-1000");
            sample.createCell(6).setCellValue(1.2);
            sample.createCell(7).setCellValue(2);
            sample.createCell(8).setCellValue("月检");
            sample.createCell(9).setCellValue("");
            sample.createCell(10).setCellValue("");
            sample.createCell(11).setCellValue("示例行，导入前可删除");
            for (int i = 0; i < HEADERS.length; i++) {
                sheet.setColumnWidth(i, 20 * 256);
            }
            writeResponse(response, workbook, "商户用电设备导入模板");
        }
    }

    public PowerDeviceImportResult importFile(MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new BizException("请选择要导入的 Excel 文件");
        }
        List<String> errors = new ArrayList<>();
        int success = 0;
        int failure = 0;
        try (Workbook workbook = WorkbookFactory.create(file.getInputStream())) {
            Sheet sheet = workbook.getSheetAt(0);
            for (int i = 1; i <= sheet.getLastRowNum(); i++) {
                Row row = sheet.getRow(i);
                if (isBlankRow(row)) {
                    continue;
                }
                try {
                    importRow(row);
                    success++;
                } catch (Exception e) {
                    failure++;
                    if (errors.size() < 100) {
                        errors.add("第 " + (i + 1) + " 行：" + errorMessage(e));
                    }
                }
            }
        }
        return new PowerDeviceImportResult(success, failure, errors);
    }

    private void importRow(Row row) {
        String merchantCode = cell(row, 0);
        String stallCode = cell(row, 1);
        String deviceName = cell(row, 2);
        if (!StringUtils.hasText(merchantCode)) {
            throw new BizException("商户代码不能为空");
        }
        if (!StringUtils.hasText(stallCode)) {
            throw new BizException("铺位编码不能为空");
        }
        if (!StringUtils.hasText(deviceName)) {
            throw new BizException("设备名称不能为空");
        }
        Merchant merchant = merchantMapper.selectOne(new LambdaQueryWrapper<Merchant>()
                .eq(Merchant::getMerchantCode, merchantCode.trim()).last("LIMIT 1"));
        if (merchant == null) {
            throw new BizException("商户代码不存在：" + merchantCode);
        }
        if (!"ACTIVE".equals(merchant.getStatus())) {
            throw new BizException("商户不是经营状态：" + merchantCode);
        }
        Stall stall = stallMapper.selectOne(new LambdaQueryWrapper<Stall>()
                .eq(Stall::getStallCode, stallCode.trim()).last("LIMIT 1"));
        if (stall == null) {
            throw new BizException("铺位编码不存在：" + stallCode);
        }
        if (stall.getCurrentMerchantId() != null && !stall.getCurrentMerchantId().equals(merchant.getId())) {
            throw new BizException("铺位 " + stallCode + " 当前商户与商户代码 " + merchantCode + " 不一致");
        }

        PowerDeviceRequest request = new PowerDeviceRequest();
        request.setMerchantId(merchant.getId());
        request.setStallId(stall.getId());
        request.setDeviceName(deviceName.trim());
        request.setDeviceType(cell(row, 3));
        request.setBrand(cell(row, 4));
        request.setModel(cell(row, 5));
        request.setRatedPowerKw(parseDecimal(cell(row, 6)));
        request.setQuantity(parseInteger(cell(row, 7), 1));
        request.setCheckCycle(cell(row, 8));
        request.setLastCheckAt(cell(row, 9));
        request.setNextCheckAt(cell(row, 10));
        request.setRemark(cell(row, 11));
        deviceService.upsertByImport(request);
    }

    private void writeHeader(Sheet sheet) {
        Row header = sheet.createRow(0);
        for (int i = 0; i < HEADERS.length; i++) {
            header.createCell(i).setCellValue(HEADERS[i]);
        }
    }

    private void writeResponse(HttpServletResponse response, Workbook workbook, String fileName) throws IOException {
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setHeader("Content-Disposition", "attachment;filename*=UTF-8''"
                + URLEncoder.encode(fileName + ".xlsx", StandardCharsets.UTF_8));
        workbook.write(response.getOutputStream());
    }

    private String cell(Row row, int index) {
        if (row == null) {
            return null;
        }
        Cell cell = row.getCell(index);
        if (cell == null) {
            return null;
        }
        if (cell.getCellType() == CellType.NUMERIC) {
            if (DateUtil.isCellDateFormatted(cell)) {
                return cell.getLocalDateTimeCellValue().format(MerchantPowerDeviceService.DATE_TIME);
            }
            return BigDecimal.valueOf(cell.getNumericCellValue()).stripTrailingZeros().toPlainString();
        }
        if (cell.getCellType() == CellType.FORMULA) {
            try {
                return cell.getStringCellValue().trim();
            } catch (IllegalStateException e) {
                return BigDecimal.valueOf(cell.getNumericCellValue()).stripTrailingZeros().toPlainString();
            }
        }
        String value = cell.getStringCellValue();
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private BigDecimal parseDecimal(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        try {
            return new BigDecimal(value.trim());
        } catch (NumberFormatException e) {
            throw new BizException("额定功率必须是数字：" + value);
        }
    }

    private Integer parseInteger(String value, Integer defaultValue) {
        if (!StringUtils.hasText(value)) {
            return defaultValue;
        }
        try {
            return new BigDecimal(value.trim()).intValue();
        } catch (NumberFormatException e) {
            throw new BizException("数量必须是整数：" + value);
        }
    }

    private boolean isBlankRow(Row row) {
        if (row == null) {
            return true;
        }
        for (int i = 0; i < HEADERS.length; i++) {
            if (StringUtils.hasText(cell(row, i))) {
                return false;
            }
        }
        return true;
    }

    private String errorMessage(Exception e) {
        return StringUtils.hasText(e.getMessage()) ? e.getMessage() : e.getClass().getSimpleName();
    }

    private String nullSafe(String value) {
        return value == null ? "" : value;
    }
}
