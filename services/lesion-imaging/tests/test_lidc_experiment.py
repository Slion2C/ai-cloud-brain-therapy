from scripts.evaluate_staged_lidc import features, ordered, rrf, select_queries

def test_text_query_does_not_include_identity_or_suspicion_score():
    row={"subjectId":"private-id","selectedAnnotation":{"directSR":[
        {"srSOPInstanceUID":"1.2.3","groupIndex":0,"fields":{
          "Texture":[{"value":"Non-solid"}],"Malignancy":[{"value":"Highly Suspicious"}],
          "Diameter":[{"value":8.0,"unit":"mm"}]}}]}}
    text=features(row)
    assert "Non-solid" in text and "8.00 mm" in text
    assert "private-id" not in text and "Suspicious" not in text

def test_identical_scores_have_stable_case_id_tie_break():
    assert ordered([1,1,1],["c","a","b"])==[1,2,0]

def test_rrf_does_not_depend_on_score_units():
    assert rrf([0,1,2],[2,1,0],["a","b","c"])==[0,2,1]

def test_query_selection_is_patient_disjoint_and_one_per_patient():
    rows=[{"caseId":str(i),"subjectId":f"p{i//2}","partition":part}
          for i,part in enumerate(["gallery","gallery","development","development","test","test"])]
    selected=select_queries(rows,50)
    assert len(selected)==2
    assert {rows[i]["partition"] for i in selected}=={"development","test"}
    assert len({rows[i]["subjectId"] for i in selected})==2
    assert not ({rows[i]["subjectId"] for i in selected}&{r["subjectId"] for r in rows if r["partition"]=="gallery"})
