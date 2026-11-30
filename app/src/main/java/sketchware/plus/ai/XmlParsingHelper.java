package sketchware.plus.ai;

import android.content.Context;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import sketchware.plus.ai.specialists.LayoutSpecialist;

public class XmlParsingHelper {

    private final SkAssistantFragment fragment;
    private final LayoutSpecialist layoutSpecialist;
    private int retryCount = 0;
    private static final int MAX_RETRIES = 3;

    public XmlParsingHelper(SkAssistantFragment fragment, LayoutSpecialist layoutSpecialist) {
        this.fragment = fragment;
        this.layoutSpecialist = layoutSpecialist;
    }

    public void resetRetryCount() {
        if (fragment != null) fragment.log("XmlParsingHelper.resetRetryCount - retryCount reset from " + retryCount + " to 0");
        retryCount = 0;
    }

    public static boolean validateXml(String xml) {
        if (xml == null || xml.trim().isEmpty() || xml.contains("<!DOCTYPE")) {
            return false;
        }
        try {
            javax.xml.parsers.DocumentBuilderFactory dbf = javax.xml.parsers.DocumentBuilderFactory.newInstance();
            dbf.setNamespaceAware(true);
            javax.xml.parsers.DocumentBuilder db = dbf.newDocumentBuilder();
            org.w3c.dom.Document doc = db.parse(new org.xml.sax.InputSource(new java.io.StringReader(xml)));
            boolean isValid = doc != null && doc.getDocumentElement() != null;
            return isValid;
        } catch (Exception e) {
            return false;
        }
    }

    public void handleXmlError(String editedXml, String errorMessage, String targetXmlName) {
        if (fragment != null) {
            fragment.log("XmlParsingHelper.handleXmlError - retryCount: " + retryCount + ", targetXmlName: " + targetXmlName + ", error: " + errorMessage);
        }
        if (retryCount < MAX_RETRIES) {
            retryCount++;
            if (fragment != null) fragment.log("XmlParsingHelper.handleXmlError - auto retrying fix (" + retryCount + "/" + MAX_RETRIES + ")");
            fragment.appendSystemMessage("XML Parse Error. Auto retrying fix (" + retryCount + "/" + MAX_RETRIES + ")...");
            autoFixXml(editedXml, errorMessage, targetXmlName);
        } else {
            retryCount = 0;
            if (fragment != null) fragment.log("XmlParsingHelper.handleXmlError - max retries reached, showing error dialog");
            Context context = fragment.getContext();
            if (context == null) return;
            new MaterialAlertDialogBuilder(context)
                    .setTitle("Parse Error")
                    .setMessage(errorMessage)
                    .setPositiveButton("Fix", (d, w) -> layoutSpecialist.applyXml(editedXml, targetXmlName))
                    .setNegativeButton("Close", null)
                    .show();
        }
    }

    public void autoFixXml(String failedXml, String errorMessage, String targetXmlName) {
        if (fragment != null) {
            fragment.log("XmlParsingHelper.autoFixXml ENTRY - targetXmlName: " + targetXmlName + ", errorMessage: " + errorMessage);
        }
        String systemPrompt = "The user provided XML that failed to parse. FIX the XML so it parses correctly. " + fragment.getXmlRules();
        String userPrompt = "Failed XML:\n" + failedXml + "\n\nError Message: " + errorMessage + "\n\nPlease provide the corrected XML.";

        Context context = fragment.getContext();
        if (context == null) return;

        AiClient.askAi(context, systemPrompt, userPrompt, AiClient.AiTemperatureType.CODE_GENERATION, new AiClient.AiCallback() {
            @Override
            public void onSuccess(String response) {
                if (fragment != null) fragment.log("XmlParsingHelper.autoFixXml SUCCESS - response length: " + (response != null ? response.length() : 0));
                if (fragment.isRequestCanceled()) return;
                if (fragment.getActivity() != null) {
                    fragment.getActivity().runOnUiThread(() -> {
                        fragment.appendAssistantMessage(new SkAssistantFragment.Message("assistant", response, targetXmlName));
                    });
                }
            }

            @Override
            public void onError(String error) {
                if (fragment != null) fragment.log("XmlParsingHelper.autoFixXml ERROR: " + error);
                if (fragment.getActivity() != null) {
                    fragment.getActivity().runOnUiThread(() -> {
                        if (!"Canceled".equals(error)) {
                            fragment.log("Auto-fix ERROR: " + error);
                            fragment.appendSystemMessage("Auto-fix failed: " + error);
                        }
                    });
                }
            }
        });
    }
}
