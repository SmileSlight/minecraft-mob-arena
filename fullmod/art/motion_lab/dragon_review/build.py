"""Build just the two project dragon rigs in an isolated staging directory."""
from pathlib import Path
import sys
sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
from batch2 import pipeline as b
from dragon_review.source import RIGS

if __name__=='__main__':
    b.BUILD_ROOT = b.SHARED_TARGET/'dragon_review'
    b.OUTPUT_ROOT = b.BUILD_ROOT/'studio'
    steps = sys.argv[1:]
    sys.argv = sys.argv[:1]
    for step in steps:
        if step=='publish':
            b.publish_solo('ender_dragon')
        else:
            {'generate':b.cmd_generate, 'blend':b.cmd_blend_worker,
             'verify':b.cmd_verify_blend_worker, 'clearance':b.cmd_verify_clearance}[step](RIGS)
