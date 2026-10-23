package com.cloudbrain.medicalrecord.service;

import com.cloudbrain.common.internal.client.AiInternalClient;
import com.cloudbrain.medicalrecord.dto.SpeakerAttributeRequest;
import com.cloudbrain.medicalrecord.dto.SpeakerAttributeResponse;
import com.cloudbrain.medicalrecord.dto.SpeakerAttributeResponse.Attribution;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class SpeakerAttributeService {

    private final AiInternalClient aiInternalClient;

    public SpeakerAttributeService(AiInternalClient aiInternalClient) {
        this.aiInternalClient = aiInternalClient;
    }

    public SpeakerAttributeResponse attribute(SpeakerAttributeRequest request) {
        List<AiInternalClient.SpeakerAttributionRequest.Segment> segments = request.segments() == null
                ? List.of()
                : request.segments().stream()
                        .map(s -> new AiInternalClient.SpeakerAttributionRequest.Segment(s.seq(), s.text()))
                        .toList();
        AiInternalClient.SpeakerAttributionResult result =
                aiInternalClient.attributeSpeakers(new AiInternalClient.SpeakerAttributionRequest(segments));
        if (result == null) {
            return new SpeakerAttributeResponse(List.of(), false, true);
        }
        List<Attribution> attributions = result.attributions() == null ? List.of() : result.attributions().stream()
                .map(a -> new Attribution(a.seq(), a.speaker(), a.confidence()))
                .toList();
        return new SpeakerAttributeResponse(attributions, result.modelUsed(), result.mockUsed());
    }
}
