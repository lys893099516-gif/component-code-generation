package com.boc.gateway.service;

import com.boc.gateway.model.Request;
import com.boc.gateway.model.Response;
import com.boc.gateway.common.FrameworkException;
import com.boc.gateway.common.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.Marker;
import org.slf4j.MarkerFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 查询本次交易可用费用优惠券服务
 * 对应流程：C-CRI_queryCopnOfTransByFee_v1
 */
@Service
public class QueryCopnOfTransByFeeService {

    private static final Logger LOG = LoggerFactory.getLogger(QueryCopnOfTransByFeeService.class);
    private static final Marker MONITOR_MARKER = MarkerFactory.getMarker("MONITOR");

    /**
     * 主流程入口
     *
     * @param request 请求对象
     * @return 响应对象
     */
    public Response process(Request request) {
        // 1. 初始化流程上下文
        Map<String, Object> context = new HashMap<>();
        context.put("reqHeader", buildReqHeaderMap(request));
        context.put("reqBody", buildReqBodyMap(request));

        // 2. 开始节点（隐含：将接口入参放入上下文）
        startNode(context);

        // 3. 判断节点：参数校验
        Map<String, Object> judgeResult = paramCheck(context);
        if (judgeResult.containsKey("checkResult") && !((Map) judgeResult.get("checkResult")).isEmpty()) {
            // 校验失败走日志-抛异常-结束
            logWithMarker(context);
            throwException(context);
            // 结束节点
            return buildErrorResponse(context);
        }

        // 4. 校验成功：赋值节点1：请求参数去除多余空格
        assignDataTrimReqBody(context);

        // 5. 赋值节点2：返回Map初始化
        assignDataInitRespMap(context);

        // 6. 判断节点：费号是否为CNY
        boolean isCNY = judgeFeeUnitIsCNY(context);
        if (!isCNY) {
            // 费号非CNY：赋值节点3：封装返回Map（totalNum=0）
            assignDataSetTotalNumZero(context);
            // 返回封装
            return buildResponseWithRespMap(context);
        } else {
            // 费号CNY：赋值节点4：组装交易机构号与客户信息
            assignDataAssembleTxnInfo(context);
            // 分组节点1：校验交易信息
            callCommonMod(context, "validateTxn");
            // 分组节点2：查询当前交易可用优惠券
            callCommonMod(context, "queryCoupon");
            // 返回封装
            return buildResponseWithRespBody(context);
        }
    }

    // ==================== 节点方法实现 ====================

    /**
     * 开始节点：将接口入参放入上下文（已在主流程入口完成）
     */
    private void startNode(Map<String, Object> context) {
        // 默认无操作
    }

    /**
     * 判断节点：参数校验（入参校验-V1.0.1）
     */
    private Map<String, Object> paramCheck(Map<String, Object> context) {
        // 模拟校验逻辑：根据condition JSON校验字段是否为空，长度等
        String checkFlag = "Y"; // 固定Y
        Object conditionObj = context.get("condition"); // 实际应来自流程定义，这里模拟
        Map<String, Object> checkResult = new HashMap<>();

        // 从上下文中获取请求头、请求体
        Map<String, String> reqHeader = (Map<String, String>) context.get("reqHeader");
        Map<String, String> reqBody = (Map<String, String>) context.get("reqBody");

        // 简单校验：检查必填字段
        List<Map<String, String>> conditions = getConditionList(); // 从流程定义获取，这里简化
        for (Map<String, String> cond : conditions) {
            String field = cond.get("field");
            String required = cond.get("required");
            Integer format = Integer.valueOf(cond.get("format"));
            if ("M".equals(required)) {
                String value = getFieldValue(field, reqHeader, reqBody);
                if (StringUtils.isEmpty(value)) {
                    checkResult.put(field, "字段不能为空");
                } else if (value.length() > format) {
                    checkResult.put(field, "字段长度超过" + format);
                }
            }
        }
        context.put("checkResult", checkResult);
        Map<String, Object> result = new HashMap<>();
        result.put("checkResult", checkResult);
        return result;
    }

    /**
     * 日志节点：用任意marker打印日志（用任意marker打印日志-V1.0.0）
     */
    private void logWithMarker(Map<String, Object> context) {
        // 根据模板定义：level=error, marker=MONITOR, message=queryCopnOfTransByFee param validation failed
        LOG.error(MONITOR_MARKER, "queryCopnOfTransByFee param validation failed");
    }

    /**
     * 抛异常节点：抛出企架异常（抛出企架异常-V1.0.0）
     */
    private void throwException(Map<String, Object> context) {
        String errorCode = "E73CE002";
        // 错误信息从上下文中获取 checkResult
        Map<String, Object> checkResult = (Map<String, Object>) context.get("checkResult");
        String errorMsg = checkResult != null ? checkResult.toString() : "参数校验失败";
        throw new FrameworkException(errorCode, errorMsg);
    }

    /**
     * 赋值节点1：请求参数去除多余空格（赋值和封装数据-V1.0.0）
     */
    private void assignDataTrimReqBody(Map<String, Object> context) {
        Map<String, String> reqBody = (Map<String, String>) context.get("reqBody");
        if (reqBody != null) {
            // 递归去除字符串值的前后空格
            reqBody.replaceAll((k, v) -> {
                if (v != null) {
                    return v.trim();
                }
                return v;
            });
            context.put("reqBody", reqBody);
        }
    }

    /**
     * 赋值节点2：返回Map初始化（赋值和封装数据-V1.0.0）
     */
    private void assignDataInitRespMap(Map<String, Object> context) {
        Map<String, Object> respMap = new HashMap<>();
        context.put("respMap", respMap);
    }

    /**
     * 判断节点：费号是否为CNY（通用条件判断-V1.0.0）
     */
    private boolean judgeFeeUnitIsCNY(Map<String, Object> context) {
        Map<String, String> reqBody = (Map<String, String>) context.get("reqBody");
        String feeUnit = reqBody != null ? reqBody.get("feeUnit") : null;
        return "CNY".equals(feeUnit);
    }

    /**
     * 赋值节点3：封装返回Map（totalNum=0）
     */
    private void assignDataSetTotalNumZero(Map<String, Object> context) {
        Map<String, Object> respMap = (Map<String, Object>) context.get("respMap");
        if (respMap == null) {
            respMap = new HashMap<>();
            context.put("respMap", respMap);
        }
        respMap.put("totalNum", "0");
    }

    /**
     * 赋值节点4：组装交易机构号与客户信息
     */
    private void assignDataAssembleTxnInfo(Map<String, Object> context) {
        Map<String, String> reqHeader = (Map<String, String>) context.get("reqHeader");
        Map<String, String> reqBody = (Map<String, String>) context.get("reqBody");
        if (reqBody == null) {
            reqBody = new HashMap<>();
            context.put("reqBody", reqBody);
        }
        // ctfTxnBranchNo = 机构编码
        reqBody.put("ctfTxnBranchNo", reqHeader.get("branchNo"));
        // entityCode
        reqBody.put("entityCode", reqHeader.get("entityCode"));
        // custId 左补0到10位
        String custId = reqBody.get("custId");
        if (custId != null) {
            custId = StringUtils.hasLength(custId) ? String.format("%10s", custId).replace(' ', '0') : custId;
            reqBody.put("custId", custId);
        }
        context.put("reqBody", reqBody);
    }

    /**
     * 分组节点：模拟调用公共模块（实时公共模板-commonMod-V1.0.1）
     *
     * @param context 上下文
     * @param type    模块类型：validateTxn 或 queryCoupon
     */
    private void callCommonMod(Map<String, Object> context, String type) {
        // 这里模拟两个公共模块的调用，实际需要整合实际微服务调用
        Map<String, String> reqBody = (Map<String, String>) context.get("reqBody");
        Map<String, Object> respBody = new HashMap<>();
        if ("validateTxn".equals(type)) {
            // 校验交易信息：假设返回成功
            LOG.info("公共模块-校验交易信息完成");
            // 入参就是reqBody，出参无变化，reqBody可能被修改
            // 此处模拟：通过验证
            context.put("reqBody", reqBody); // 可能被修改
        } else if ("queryCoupon".equals(type)) {
            // 查询当前交易可用优惠券
            LOG.info("公共模块-查询优惠券完成");
            // 模拟返回优惠券列表
            List<Map<String, Object>> couponList = new ArrayList<>();
            Map<String, Object> coupon = new HashMap<>();
            coupon.put("couponId", "CPN123456");
            coupon.put("couponName", "手续费减免券");
            coupon.put("discountAmount", "20.00");
            couponList.add(coupon);
            respBody.put("totalNum", String.valueOf(couponList.size()));
            respBody.put("resultList", couponList);
            respBody.put("pageIndex", reqBody.get("pageIndex"));
            context.put("respBody", respBody);
        }
    }

    /**
     * 返回封装节点（返回dbspResponse-V1.0.1）- 当费号非CNY时使用
     */
    private Response buildResponseWithRespMap(Map<String, Object> context) {
        Map<String, Object> respMap = (Map<String, Object>) context.get("respMap");
        // 构建响应头
        Map<String, String> respHeader = buildRespHeader(context);
        // 构建响应
        Response response = new Response();
        // 设置响应头字段
        response.setFormatVer(respHeader.get("formatVer"));
        response.setGlobalSerNo(respHeader.get("globalSerNo"));
        response.setTxnSerNo(respHeader.get("txnSerNo"));
        response.setParentTxnSerNo(respHeader.get("parentTxnSerNo"));
        response.setExecCode(respHeader.get("execCode"));
        response.setRespTime(respHeader.get("respTime"));
        response.setRespStatus("00");
        response.setMsgStatus("2");
        response.setZipMethod("00");
        response.setEncryptFlag("0");
        response.setEncryptKeyVer("0");
        response.setInitialVector("0");
        response.setSerNo(respHeader.get("serNo"));
        response.setParentSerNo(respHeader.get("parentSerNo"));
        // 设置响应体字段
        if (respMap != null) {
            response.setTotalNum((String) respMap.getOrDefault("totalNum", "0"));
            response.setPageIndex((String) respMap.getOrDefault("pageIndex", null));
            response.setResultList((List<Map<String, Object>>) respMap.getOrDefault("resultList", null));
        }
        return response;
    }

    /**
     * 返回封装节点（返回dbspResponse-V1.0.1）- 当费号CNY时使用
     */
    private Response buildResponseWithRespBody(Map<String, Object> context) {
        Map<String, Object> respBody = (Map<String, Object>) context.get("respBody");
        // 构建响应头
        Map<String, String> respHeader = buildRespHeader(context);
        Response response = new Response();
        response.setFormatVer(respHeader.get("formatVer"));
        response.setGlobalSerNo(respHeader.get("globalSerNo"));
        response.setTxnSerNo(respHeader.get("txnSerNo"));
        response.setParentTxnSerNo(respHeader.get("parentTxnSerNo"));
        response.setExecCode(respHeader.get("execCode"));
        response.setRespTime(respHeader.get("respTime"));
        response.setRespStatus("00");
        response.setMsgStatus("2");
        response.setZipMethod("00");
        response.setEncryptFlag("0");
        response.setEncryptKeyVer("0");
        response.setInitialVector("0");
        response.setSerNo(respHeader.get("serNo"));
        response.setParentSerNo(respHeader.get("parentSerNo"));
        // 设置响应体
        if (respBody != null) {
            response.setTotalNum((String) respBody.getOrDefault("totalNum", "0"));
            response.setPageIndex((String) respBody.getOrDefault("pageIndex", null));
            response.setResultList((List<Map<String, Object>>) respBody.getOrDefault("resultList", null));
        }
        return response;
    }

    /**
     * 构建错误响应（校验失败时最终结束节点）
     */
    private Response buildErrorResponse(Map<String, Object> context) {
        // 异常已抛出，实际情况不会执行到这里，但保留兼容
        return null;
    }

    // ==================== 辅助方法 ====================

    /**
     * 从请求对象构建请求头Map
     */
    private Map<String, String> buildReqHeaderMap(Request request) {
        Map<String, String> map = new HashMap<>();
        map.put("formatVer", request.getFormatVer());
        map.put("globalSerNo", request.getGlobalSerNo());
        map.put("txnSerNo", request.getTxnSerNo());
        map.put("parentTxnSerNo", request.getParentTxnSerNo());
        map.put("requestTime", request.getRequestTime());
        map.put("callCode", request.getCallCode());
        map.put("targetSerCode", request.getTargetSerCode());
        map.put("apiCode", request.getApiCode());
        map.put("apiVer", request.getApiVer());
        map.put("channelCode", request.getChannelCode());
        map.put("entityCode", request.getEntityCode());
        map.put("branchNo", request.getBranchNo());
        map.put("shardingInstanceCode", request.getShardingInstanceCode());
        map.put("shardingType", request.getShardingType());
        map.put("shardingKey", request.getShardingKey());
        map.put("msgLvl", request.getMsgLvl());
        map.put("msgStatus", request.getMsgStatus());
        map.put("zipMethod", request.getZipMethod());
        map.put("encryptFlag", request.getEncryptFlag());
        map.put("encryptKeyVer", request.getEncryptKeyVer());
        map.put("initialVector", request.getInitialVector());
        map.put("serNo", request.getSerNo());
        map.put("parentSerNo", request.getParentSerNo());
        return map;
    }

    /**
     * 从请求对象构建请求体Map
     */
    private Map<String, String> buildReqBodyMap(Request request) {
        Map<String, String> map = new HashMap<>();
        map.put("custId", request.getCustId());
        map.put("verifyFlag", request.getVerifyFlag());
        map.put("usePrd", request.getUsePrd());
        map.put("feeUnit", request.getFeeUnit());
        map.put("useFee1", request.getUseFee1());
        map.put("useFee2", request.getUseFee2());
        map.put("useFee3", request.getUseFee3());
        map.put("useFee4", request.getUseFee4());
        map.put("useFee5", request.getUseFee5());
        map.put("pageIndex", request.getPageIndex());
        map.put("ctfTxnTellerNo", request.getCtfTxnTellerNo());
        map.put("txnCCRITxnNo", request.getTxnCCRITxnNo());
        map.put("txnBnkNo", request.getTxnBnkNo());
        map.put("txnSysId", request.getTxnSysId());
        map.put("channelId", request.getChannelId());
        map.put("txnCCRISerial", request.getTxnCCRISerial());
        return map;
    }

    /**
     * 构建响应头Map（从请求头复制部分字段，再加上执行方信息等）
     */
    private Map<String, String> buildRespHeader(Map<String, Object> context) {
        Map<String, String> reqHeader = (Map<String, String>) context.get("reqHeader");
        Map<String, String> respHeader = new HashMap<>();
        if (reqHeader != null) {
            respHeader.put("formatVer", reqHeader.get("formatVer"));
            respHeader.put("globalSerNo", reqHeader.get("globalSerNo"));
            respHeader.put("txnSerNo", reqHeader.get("txnSerNo"));
            respHeader.put("parentTxnSerNo", reqHeader.get("parentTxnSerNo"));
            respHeader.put("serNo", reqHeader.get("serNo"));
            respHeader.put("parentSerNo", reqHeader.get("parentSerNo"));
        }
        // 补充执行方编码（假设固定）
        respHeader.put("execCode", "0000010000001"); // 6位应用系统编码+7位部署单元编号
        // 响应时间
        respHeader.put("respTime", new java.text.SimpleDateFormat("yyyyMMdd HH:mm:ss.SSS").format(new java.util.Date()));
        return respHeader;
    }

    /**
     * 获取校验条件列表（实际应从流程配置读取，这里根据接口定义模拟）
     */
    private List<Map<String, String>> getConditionList() {
        // 由于流程定义中condition很长，这里仅作为示例返回部分
        List<Map<String, String>> list = new ArrayList<>();
        // 示例：必填字段校验
        addCondition(list, "reqHeader.formatVer", "M", "2");
        addCondition(list, "reqHeader.globalSerNo", "M", "34");
        addCondition(list, "reqBody.custId", "M", "10");
        // ... 其余省略，实际应全部从流程定义解析
        return list;
    }

    private void addCondition(List<Map<String, String>> list, String field, String required, String format) {
        Map<String, String> cond = new HashMap<>();
        cond.put("field", field);
        cond.put("required", required);
        cond.put("format", format);
        list.add(cond);
    }

    /**
     * 从上下文中获取字段值（字段名以reqHeader.或reqBody.开头）
     */
    private String getFieldValue(String field, Map<String, String> reqHeader, Map<String, String> reqBody) {
        if (field.startsWith("reqHeader.")) {
            String key = field.substring("reqHeader.".length());
            return reqHeader.get(key);
        } else if (field.startsWith("reqBody.")) {
            String key = field.substring("reqBody.".length());
            return reqBody.get(key);
        }
        return null;
    }
}